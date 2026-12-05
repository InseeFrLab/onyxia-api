package fr.insee.onyxia.api.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(classes = {JsonSchemaResolutionService.class, JsonSchemaRegistryService.class})
@TestPropertySource(properties = "schema.bundled.enabled=false")
class JsonSchemaBundledSchemasDisabledTest {

    @TempDir static Path externalDirectory;

    @DynamicPropertySource
    static void externalSchemaDirectory(DynamicPropertyRegistry registry) throws IOException {
        Files.writeString(
                externalDirectory.resolve("nodeSelector.json"),
                """
                {"type": "object", "title": "External Node Selector"}
                """);
        registry.add("external.schema.directory", externalDirectory::toString);
    }

    private final ObjectMapper mapper = new ObjectMapper();

    @Autowired JsonSchemaResolutionService resolutionService;

    @Autowired JsonSchemaRegistryService registryService;

    @Test
    void bundledSchemasAreNotLoaded() {
        assertNull(registryService.getSchema(List.of(), "ide/ingress.json"));
        assertNull(registryService.getSchema(List.of(), "ide/resources.json"));
        assertNull(registryService.getSchema(List.of(), "tolerations.json"));
    }

    @Test
    void externalSchemasAreStillLoaded() {
        JsonNode nodeSelector = registryService.getSchema(List.of(), "nodeSelector.json");
        assertNotNull(nodeSelector);
        assertEquals("External Node Selector", nodeSelector.path("title").asString());
    }

    @Test
    void resolutionKeepsLocalSchemaForMissingReference() throws IOException {
        JsonNode schema =
                mapper.readTree(
                        """
                        {
                          "type": "object",
                          "properties": {
                            "ingress": {
                              "type": "object",
                              "default": {"hostname": "chart-example.local"},
                              "x-onyxia": {"overwriteSchemaWith": "ide/ingress.json"}
                            }
                          }
                        }
                        """);

        JsonNode ingress =
                resolutionService.resolveReferences(schema, List.of()).at("/properties/ingress");

        assertEquals("ide/ingress.json", ingress.at("/x-onyxia/overwriteSchemaWith").asString());
        assertEquals("chart-example.local", ingress.at("/default/hostname").asString());
    }

    @Test
    void resolutionStillAppliesExternalSchema() throws IOException {
        JsonNode schema =
                mapper.readTree(
                        """
                        {
                          "type": "object",
                          "properties": {
                            "nodeSelector": {
                              "type": "object",
                              "default": {},
                              "x-onyxia": {"overwriteSchemaWith": "nodeSelector.json"}
                            }
                          }
                        }
                        """);

        JsonNode nodeSelector =
                resolutionService
                        .resolveReferences(schema, List.of())
                        .at("/properties/nodeSelector");

        assertEquals("External Node Selector", nodeSelector.path("title").asString());
        assertTrue(nodeSelector.at("/x-onyxia/overwriteSchemaWith").isMissingNode());
    }
}

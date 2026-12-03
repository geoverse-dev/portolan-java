package dev.geoverse.portolan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PortolanCatalogTest {
  @TempDir Path tempDir;

  @Test
  void opensCatalogAndTraversesCollectionsItemsAndAssets() throws Exception {
    writeJson(
        tempDir.resolve("catalog.json"),
        """
        {
          "type": "Catalog",
          "stac_version": "1.1.0",
          "id": "demo",
          "description": "Demo catalog",
          "links": [
            {"rel": "child", "href": "./roads/collection.json", "type": "application/json"}
          ]
        }
        """);
    writeJson(
        tempDir.resolve("roads/collection.json"),
        """
        {
          "type": "Collection",
          "stac_version": "1.1.0",
          "id": "roads",
          "description": "Roads",
          "license": "CC-BY-4.0",
          "extent": {
            "spatial": {"bbox": [[-71.0, -35.0, -70.0, -34.0]]},
            "temporal": {"interval": [[null, null]]}
          },
          "links": [{"rel": "item", "href": "./road-1/road-1.json"}],
          "assets": {
            "data": {
              "href": "./roads.parquet",
              "type": "application/vnd.apache.parquet",
              "roles": ["data"]
            }
          }
        }
        """);
    writeJson(
        tempDir.resolve("roads/road-1/road-1.json"),
        """
        {
          "type": "Feature",
          "stac_version": "1.1.0",
          "id": "road-1",
          "collection": "roads",
          "geometry": null,
          "bbox": [-71.0, -35.0, -70.0, -34.0],
          "properties": {"datetime": null},
          "links": [],
          "assets": {
            "data": {
              "href": "./road-1.parquet",
              "type": "application/vnd.apache.parquet",
              "roles": ["data"]
            }
          }
        }
        """);

    PortolanCatalog catalog = PortolanCatalog.open(tempDir);
    List<PortolanCollection> collections = catalog.collections();
    List<PortolanItem> items = collections.get(0).items();
    PortolanAsset collectionAsset = collections.get(0).assets().get(0);
    PortolanAsset itemAsset = items.get(0).assets().get(0);

    assertEquals("demo", catalog.id());
    assertEquals(List.of("roads"), collections.stream().map(PortolanCollection::id).toList());
    assertEquals(List.of("road-1"), items.stream().map(PortolanItem::id).toList());
    assertEquals(tempDir.resolve("roads/roads.parquet").toUri(), collectionAsset.href());
    assertEquals("application/vnd.apache.parquet", collectionAsset.mediaType());
    assertEquals(AssetFormat.GEOPARQUET, collectionAsset.format());
    assertEquals(List.of("data"), collectionAsset.roles());
    assertEquals(tempDir.resolve("roads/road-1/road-1.parquet").toUri(), itemAsset.href());
  }

  @Test
  void opensCatalogFromFileUriAndExposesDefensiveDataCopies() throws Exception {
    writeJson(
        tempDir.resolve("catalog.json"),
        """
        {
          "type": "Catalog",
          "stac_version": "1.1.0",
          "id": "demo",
          "description": "Demo catalog",
          "links": []
        }
        """);

    PortolanCatalog catalog = PortolanCatalog.open(tempDir.resolve("catalog.json").toUri());
    catalog.data().put("id", "changed");

    assertEquals("demo", catalog.id());
    assertEquals(tempDir.resolve("catalog.json").toUri(), catalog.href());
  }

  @Test
  void traversesNestedChildCatalogs() throws Exception {
    writeJson(
        tempDir.resolve("catalog.json"),
        """
        {
          "type": "Catalog",
          "stac_version": "1.1.0",
          "id": "root",
          "description": "Root catalog",
          "links": [{"rel": "child", "href": "./transport/catalog.json"}]
        }
        """);
    writeJson(
        tempDir.resolve("transport/catalog.json"),
        """
        {
          "type": "Catalog",
          "stac_version": "1.1.0",
          "id": "transport",
          "description": "Transport catalog",
          "links": [{"rel": "child", "href": "./roads/collection.json"}]
        }
        """);
    writeJson(
        tempDir.resolve("transport/roads/collection.json"),
        """
        {
          "type": "Collection",
          "stac_version": "1.1.0",
          "id": "roads",
          "description": "Roads",
          "license": "CC-BY-4.0",
          "extent": {"spatial": {"bbox": [[-71, -35, -70, -34]]}, "temporal": {"interval": [[null, null]]}},
          "links": []
        }
        """);

    PortolanCatalog catalog = PortolanCatalog.open(tempDir.resolve("catalog.json"));

    assertEquals(List.of("roads"), catalog.collections().stream().map(PortolanCollection::id).toList());
  }

  @Test
  void stopsAtCatalogCyclesAndIgnoresUnknownChildren() throws Exception {
    writeJson(
        tempDir.resolve("catalog.json"),
        """
        {
          "type": "Catalog",
          "id": "root",
          "links": [
            {"rel": "self", "href": "./catalog.json"},
            {"rel": "child", "href": "./nested/catalog.json"},
            {"rel": "child", "href": "./unknown.json"}
          ]
        }
        """);
    writeJson(
        tempDir.resolve("nested/catalog.json"),
        """
        {
          "type": "Catalog",
          "id": "nested",
          "links": [
            {"rel": "child", "href": "../catalog.json"},
            {"rel": "child", "href": "./collection.json"}
          ]
        }
        """);
    writeJson(tempDir.resolve("unknown.json"), "{\"type\":\"Feature\",\"id\":\"ignored\"}");
    writeJson(
        tempDir.resolve("nested/collection.json"),
        "{\"type\":\"Collection\",\"id\":\"roads\"}");

    PortolanCatalog catalog = PortolanCatalog.open(tempDir);

    assertEquals(List.of("roads"), catalog.collections().stream().map(PortolanCollection::id).toList());
  }

  @Test
  void tolerantTraversalKeepsIndependentResultsAndDiagnostics() throws Exception {
    writeJson(
        tempDir.resolve("catalog.json"),
        """
        {"type":"Catalog","id":"root","links":[
          {"rel":"child","href":"a.json"},
          {"rel":"child","href":"missing.json"},
          {"rel":"child","href":"broken.json"},
          {"rel":"child","href":"nested.json"},
          {"rel":"alternate","href":"ignored.json"}]}
        """);
    writeJson(tempDir.resolve("a.json"),
        "{\"type\":\"Collection\",\"id\":\"a\",\"links\":[]}");
    writeJson(tempDir.resolve("broken.json"), "{");
    writeJson(
        tempDir.resolve("nested.json"),
        """
        {"type":"Catalog","id":"nested","links":[
          {"rel":"child","href":"catalog.json"},
          {"rel":"child","href":"ignored.json"}]}
        """);
    writeJson(tempDir.resolve("ignored.json"),
        "{\"type\":\"Feature\",\"id\":\"ignored\",\"links\":[]}");

    PortolanTraversalResult<PortolanCollection> result =
        PortolanCatalog.open(tempDir).collectionsTolerant();

    assertEquals(List.of("a"), result.entries().stream().map(PortolanCollection::id).toList());
    assertEquals(List.of("NOT_FOUND", "INVALID_JSON"),
        result.diagnostics().stream().map(PortolanTraversalDiagnostic::code).toList());
    assertTrue(result.diagnostics().stream()
        .allMatch(diagnostic -> "read_child".equals(diagnostic.operation())));
    assertFalse(result.complete());
  }

  @Test
  void tolerantItemTraversalHandlesNestedCatalogsCyclesAndFailures() throws Exception {
    writeJson(
        tempDir.resolve("catalog.json"),
        """
        {"type":"Catalog","id":"root","links":[
          {"rel":"item","href":"a.json"},
          {"rel":"item","href":"missing.json"},
          {"rel":"child","href":"nested.json"}]}
        """);
    writeJson(tempDir.resolve("a.json"),
        "{\"type\":\"Feature\",\"id\":\"a\",\"links\":[]}");
    writeJson(
        tempDir.resolve("nested.json"),
        """
        {"type":"Catalog","id":"nested","links":[
          {"rel":"item","href":"c.json"},
          {"rel":"child","href":"catalog.json"},
          {"rel":"child","href":"collection.json"}]}
        """);
    writeJson(tempDir.resolve("c.json"),
        "{\"type\":\"Feature\",\"id\":\"c\",\"links\":[]}");
    writeJson(tempDir.resolve("collection.json"),
        "{\"type\":\"Collection\",\"id\":\"stop\",\"links\":[]}");

    PortolanCatalog catalog = PortolanCatalog.open(tempDir);
    assertThrows(PortolanReadException.class, catalog::items);
    PortolanTraversalResult<PortolanItem> result = catalog.itemsTolerant();

    assertEquals(List.of("a", "c"), result.entries().stream().map(PortolanItem::id).toList());
    assertEquals(List.of("read_item"),
        result.diagnostics().stream().map(PortolanTraversalDiagnostic::operation).toList());
    assertEquals("Linked document was not found", result.diagnostics().get(0).message());

    PortolanCollection collection = new PortolanCollection(catalog.data(), catalog.href(),
        uri -> JsonSupport.readObject(uri));
    assertEquals(List.of("a", "c"),
        collection.itemsTolerant().entries().stream().map(PortolanItem::id).toList());
  }

  @Test
  void tolerantTraversalReportsCompleteAndSanitizesRemoteReferences() {
    PortolanCatalog empty = new PortolanCatalog(
        JsonSupport.readObject("{\"type\":\"Catalog\",\"id\":\"empty\",\"links\":[]}"),
        URI.create("https://example.test/catalog.json"), uri -> JsonSupport.readObject("{}"));
    assertTrue(empty.collectionsTolerant().complete());

    PortolanCatalog failing = new PortolanCatalog(
        JsonSupport.readObject("""
            {"type":"Catalog","id":"root","links":[
              {"rel":"child","href":"https://user:secret@example.test/x.json?token=x#part"}]}
            """),
        URI.create("https://example.test/catalog.json"),
        uri -> { throw new PortolanReadException(
            PortolanReadException.Code.READ_ERROR, "unavailable"); });

    PortolanTraversalDiagnostic diagnostic =
        failing.collectionsTolerant().diagnostics().get(0);
    assertEquals(URI.create("https://example.test/x.json"), diagnostic.reference());
    assertEquals("Linked document could not be read", diagnostic.message());
  }

  @Test
  void documentAccessorsIgnoreInvalidLinksAssetsAndItems() throws Exception {
    writeJson(tempDir.resolve("ignored.json"), "{\"type\":\"Catalog\",\"id\":\"ignored\",\"links\":[]}");
    writeJson(
        tempDir.resolve("item.json"),
        """
        {
          "type": "Feature",
          "id": "road-1",
          "collection": "roads",
          "properties": {},
          "links": [],
          "assets": {}
        }
        """);
    PortolanCollection collection =
        new PortolanCollection(
            JsonSupport.readObject(
                """
                {
                  "type": "Collection",
                  "id": "roads",
                  "links": [
                    "not an object",
                    {"rel": "self"},
                    {"href": "./missing-rel.json"},
                    {"rel": "root", "href": "./ignored.json"},
                    {"rel": "item", "href": "./ignored.json"},
                    {"rel": "item", "href": "./item.json", "type": "application/json", "title": "Item"}
                  ],
                  "assets": {
                    "bad": "not an object",
                    "missing_href": {"type": "application/vnd.apache.parquet"},
                    "media_type": {
                      "href": "./roads.parquet",
                      "media_type": "application/vnd.apache.parquet",
                      "roles": ["data", 5],
                      "title": "Roads",
                      "description": "Road network"
                    }
                  }
                }
                """),
            tempDir.resolve("collection.json").toUri());

    List<PortolanLink> links = collection.links();
    List<PortolanAsset> assets = collection.assets();

    assertEquals(List.of("root", "item", "item"), links.stream().map(PortolanLink::rel).toList());
    assertEquals(List.of("road-1"), collection.items().stream().map(PortolanItem::id).toList());
    assertEquals(1, assets.size());
    assertEquals("media_type", assets.get(0).key());
    assertEquals("application/vnd.apache.parquet", assets.get(0).mediaType());
    assertEquals(List.of("data"), assets.get(0).roles());
    assertEquals("Roads", assets.get(0).title());
    assertEquals("Road network", assets.get(0).description());
  }

  @Test
  void documentAccessorsReturnEmptyListsWhenLinksAndAssetsAreAbsent() {
    PortolanCollection collection =
        new PortolanCollection(
            JsonSupport.readObject("{\"type\":\"Collection\",\"id\":\"empty\"}"),
            tempDir.resolve("collection.json").toUri());

    assertEquals(List.of(), collection.links());
    assertEquals(List.of(), collection.assets());
    assertEquals(List.of(), collection.items());
  }

  @Test
  void resolvesRelativeHrefsWithSpacesWithoutChangingExistingEscapes() {
    PortolanCollection collection =
        new PortolanCollection(
            JsonSupport.readObject(
                """
                {
                  "type": "Collection",
                  "id": "roads",
                  "links": [
                    {
                      "rel": "item",
                      "href": "./Items and maps/item%201.json?name=road map#part one"
                    }
                  ],
                  "assets": {
                    "data": {
                      "href": "./Linee impianto a fune.parquet?download=full map#sheet one"
                    }
                  }
                }
                """),
            URI.create("https://example.test/demo/collection.json"));

    assertEquals(
        "https://example.test/demo/Items%20and%20maps/item%201.json?name=road%20map#part%20one",
        collection.links().get(0).href().toString());
    assertEquals(
        "https://example.test/demo/Linee%20impianto%20a%20fune.parquet?download=full%20map#sheet%20one",
        collection.assets().get(0).href().toString());
  }

  @Test
  void reportsMalformedHrefWithDocumentContext() {
    PortolanCollection collection =
        new PortolanCollection(
            JsonSupport.readObject(
                """
                {"type":"Collection","id":"roads","links":[
                  {"rel":"item","href":"http://[invalid"}
                ]}
                """),
            URI.create("https://example.test/demo/collection.json"));

    IllegalArgumentException error =
        assertThrows(IllegalArgumentException.class, collection::links);

    assertTrue(error.getMessage().contains("Invalid href"));
    assertTrue(error.getMessage().contains("http://[invalid"));
  }

  @Test
  void documentAccessorsRejectWrongContainerShapesAndOptionalRoleShapes() {
    PortolanCollection invalidContainers =
        new PortolanCollection(
            JsonSupport.readObject("{\"links\":{},\"assets\":[]}"),
            tempDir.resolve("invalid.json").toUri());
    PortolanCollection optionalRoles =
        new PortolanCollection(
            JsonSupport.readObject(
                """
                {
                  "assets": {
                    "without_roles": {"href": "./one.parquet"},
                    "invalid_roles": {"href": "./two.parquet", "roles": "data"}
                  }
                }
                """),
            tempDir.resolve("roles.json").toUri());

    assertEquals(List.of(), invalidContainers.links());
    assertEquals(List.of(), invalidContainers.assets());
    assertTrue(optionalRoles.assets().stream().allMatch(asset -> asset.roles().isEmpty()));
  }

  @Test
  void validatorReportsCatalogCollectionItemAndAssetErrors() throws Exception {
    writeJson(
        tempDir.resolve("catalog.json"),
        """
        {
          "type": "Catalog",
          "stac_version": "1.1.0",
          "id": "demo",
          "description": "Demo catalog",
          "links": [{"rel": "child", "href": "./roads/collection.json"}]
        }
        """);
    writeJson(
        tempDir.resolve("roads/collection.json"),
        """
        {
          "type": "Collection",
          "stac_version": "1.1.0",
          "id": "roads",
          "description": "Roads",
          "extent": {"spatial": {"bbox": [[-71, -35, -70, -34]]}, "temporal": {"interval": [[null, null]]}},
          "links": [{"rel": "item", "href": "./road-1/road-1.json"}],
          "assets": {"data": {"type": "application/vnd.apache.parquet"}}
        }
        """);
    writeJson(
        tempDir.resolve("roads/road-1/road-1.json"),
        """
        {
          "type": "Feature",
          "stac_version": "1.1.0",
          "id": "road-1",
          "properties": {"datetime": null},
          "links": [],
          "assets": {"data": {"href": "./road-1.parquet"}}
        }
        """);

    ValidationResult result = PortolanValidator.validate(PortolanCatalog.open(tempDir));

    assertFalse(result.valid());
    assertEquals(
        List.of(
            "collection.roads.license",
            "collection.roads.assets.data.href",
            "item.road-1.collection"),
        result.errors().stream().map(ValidationError::path).toList());
  }

  @Test
  void validatorReportsShapeErrorsForLinksAssetsExtentAndProperties() throws Exception {
    writeJson(
        tempDir.resolve("catalog.json"),
        """
        {
          "type": "Catalog",
          "stac_version": "1.1.0",
          "id": "demo",
          "description": "Demo catalog",
          "links": [{"rel": "child", "href": "./roads/collection.json"}]
        }
        """);
    writeJson(
        tempDir.resolve("roads/collection.json"),
        """
        {
          "type": "Collection",
          "stac_version": "1.1.0",
          "id": "roads",
          "description": "Roads",
          "license": "CC-BY-4.0",
          "extent": "not an object",
          "links": ["not an object", {"rel": "item", "href": "./road-1/road-1.json"}],
          "assets": ["not an object"]
        }
        """);
    writeJson(
        tempDir.resolve("roads/road-1/road-1.json"),
        """
        {
          "type": "Feature",
          "stac_version": "1.1.0",
          "id": "road-1",
          "collection": "roads",
          "properties": [],
          "links": "not an array",
          "assets": {"bad": "not an object"}
        }
        """);

    ValidationResult result = PortolanValidator.validate(PortolanCatalog.open(tempDir));

    assertFalse(result.valid());
    assertEquals(
        List.of(
            "collection.roads.extent",
            "collection.roads.links[0]",
            "collection.roads.assets",
            "item.road-1.properties",
            "item.road-1.links",
            "item.road-1.assets.bad"),
        result.errors().stream().map(ValidationError::path).toList());
  }

  private static void writeJson(Path path, String json) throws Exception {
    Files.createDirectories(path.getParent());
    Files.writeString(path, json);
  }
}

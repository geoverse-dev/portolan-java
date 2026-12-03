package dev.geoverse.portolan;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import tools.jackson.databind.node.ObjectNode;

final class PortolanTraversal {
  private PortolanTraversal() {}

  static List<PortolanItem> items(
      ObjectNode data, URI href, StacDocumentReader reader) {
    List<PortolanItem> entries = new ArrayList<>();
    collectItems(data, href, reader, new HashSet<>(), entries, null);
    return List.copyOf(entries);
  }

  static PortolanTraversalResult<PortolanCollection> collectionsTolerant(
      ObjectNode data, URI href, StacDocumentReader reader) {
    List<PortolanCollection> entries = new ArrayList<>();
    List<PortolanTraversalDiagnostic> diagnostics = new ArrayList<>();
    collectCollections(data, href, reader, new HashSet<>(), entries, diagnostics);
    return new PortolanTraversalResult<>(entries, diagnostics);
  }

  static PortolanTraversalResult<PortolanItem> itemsTolerant(
      ObjectNode data, URI href, StacDocumentReader reader) {
    List<PortolanItem> entries = new ArrayList<>();
    List<PortolanTraversalDiagnostic> diagnostics = new ArrayList<>();
    collectItems(data, href, reader, new HashSet<>(), entries, diagnostics);
    return new PortolanTraversalResult<>(entries, diagnostics);
  }

  private static void collectCollections(
      ObjectNode data, URI href, StacDocumentReader reader, Set<URI> visited,
      List<PortolanCollection> entries, List<PortolanTraversalDiagnostic> diagnostics) {
    if (!visited.add(href)) return;
    PortolanDocument current = PortolanDocuments.from(data, href, reader);
    for (PortolanLink link : current.links()) {
      if (!"child".equals(link.rel())) continue;
      ObjectNode child;
      try {
        child = reader.read(link.href());
      } catch (PortolanReadException failure) {
        diagnostics.add(diagnostic(failure, link.href(), href, "read_child"));
        continue;
      }
      String type = JsonSupport.text(child, "type");
      if ("Collection".equals(type)) {
        entries.add(new PortolanCollection(child, link.href(), reader));
      } else if ("Catalog".equals(type)) {
        collectCollections(child, link.href(), reader, visited, entries, diagnostics);
      }
    }
  }

  private static void collectItems(
      ObjectNode data, URI href, StacDocumentReader reader, Set<URI> visited,
      List<PortolanItem> entries, List<PortolanTraversalDiagnostic> diagnostics) {
    if (!visited.add(href)) return;
    PortolanDocument current = PortolanDocuments.from(data, href, reader);
    for (PortolanLink link : current.links()) {
      if (!("item".equals(link.rel()) || "child".equals(link.rel()))) continue;
      String operation = "item".equals(link.rel()) ? "read_item" : "read_child";
      ObjectNode child;
      try {
        child = reader.read(link.href());
      } catch (PortolanReadException failure) {
        if (diagnostics == null) throw failure;
        diagnostics.add(diagnostic(failure, link.href(), href, operation));
        continue;
      }
      String type = JsonSupport.text(child, "type");
      if ("item".equals(link.rel()) && "Feature".equals(type)) {
        entries.add(new PortolanItem(child, link.href(), reader));
      } else if ("child".equals(link.rel()) && "Catalog".equals(type)) {
        collectItems(child, link.href(), reader, visited, entries, diagnostics);
      }
    }
  }

  private static PortolanTraversalDiagnostic diagnostic(
      PortolanReadException failure, URI reference, URI parent, String operation) {
    String message = switch (failure.code()) {
      case NOT_FOUND -> "Linked document was not found";
      case INVALID_JSON -> "Linked document contains invalid JSON";
      default -> "Linked document could not be read";
    };
    return new PortolanTraversalDiagnostic(
        failure.code().name(), safe(reference), safe(parent), operation, message);
  }

  private static URI safe(URI uri) {
    if ("file".equals(uri.getScheme())) {
      return URI.create(uri.toString().replaceFirst("[?#].*$", ""));
    }
    try {
      return new URI(uri.getScheme(), null, uri.getHost(), uri.getPort(), uri.getPath(), null, null);
    } catch (URISyntaxException failure) {
      throw new IllegalArgumentException("Cannot sanitize traversal reference", failure);
    }
  }
}

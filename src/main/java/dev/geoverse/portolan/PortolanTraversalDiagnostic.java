package dev.geoverse.portolan;

import java.net.URI;
import java.util.Objects;

/** One linked-document failure omitted during tolerant traversal. */
public record PortolanTraversalDiagnostic(
    String code, URI reference, URI parentReference, String operation, String message) {
  public PortolanTraversalDiagnostic {
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(parentReference, "parentReference");
    Objects.requireNonNull(operation, "operation");
    Objects.requireNonNull(message, "message");
  }
}

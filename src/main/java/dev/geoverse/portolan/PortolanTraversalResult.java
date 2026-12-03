package dev.geoverse.portolan;

import java.util.List;

/** Immutable partial traversal results and their diagnostics. */
public record PortolanTraversalResult<T extends PortolanDocument>(
    List<T> entries, List<PortolanTraversalDiagnostic> diagnostics) {
  public PortolanTraversalResult {
    entries = List.copyOf(entries);
    diagnostics = List.copyOf(diagnostics);
  }

  public boolean complete() {
    return diagnostics.isEmpty();
  }
}

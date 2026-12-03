package dev.geoverse.portolan;

/** One validation finding. */
public record ValidationError(String code, String path, String message) {}

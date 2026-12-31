package dev.aika.guil.ui;

/** A parse error at a one-based line and column in the GCSS input. */
public record GcssDiagnostic(int line, int column, String message) { }

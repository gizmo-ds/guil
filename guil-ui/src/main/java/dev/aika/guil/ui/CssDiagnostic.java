package dev.aika.guil.ui;

/** A parse error at a one-based line and column in the CSS input. */
public record CssDiagnostic(int line, int column, String message) { }

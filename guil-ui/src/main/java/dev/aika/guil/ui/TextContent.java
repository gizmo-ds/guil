package dev.aika.guil.ui;

/** Reusable label content. Each control creates its own retained node for measurement and painting. */
public sealed interface TextContent permits RichText, HostText { }

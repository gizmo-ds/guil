package dev.aika.guil.ui;

/**
 * Reusable label content in logical reading order. Each control creates its own retained node
 * and resolves alignment using that node's layout direction.
 */
public sealed interface TextContent permits RichText, HostText { }

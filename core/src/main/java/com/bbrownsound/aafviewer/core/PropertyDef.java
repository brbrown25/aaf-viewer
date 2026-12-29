package com.bbrownsound.aafviewer.core;

/**
 * A property from the file's dictionary.
 *
 * @param pid the number that stands for the property inside this file
 * @param type the identifier of its type
 */
public record PropertyDef(int pid, String name, Auid type, boolean optional) {}

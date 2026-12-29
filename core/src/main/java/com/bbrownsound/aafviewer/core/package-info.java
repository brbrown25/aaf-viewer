/**
 * Reads AAF files without the AAF SDK.
 *
 * <p>Start with {@link com.bbrownsound.aafviewer.core.AafFile#open}. The result is the file's tree
 * of {@link com.bbrownsound.aafviewer.core.AafObject}s. Names and types come from the dictionary
 * that every AAF file carries, so vendor extensions decode the same way as standard properties.
 */
package com.bbrownsound.aafviewer.core;

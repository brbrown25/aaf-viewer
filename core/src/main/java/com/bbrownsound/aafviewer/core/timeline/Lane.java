package com.bbrownsound.aafviewer.core.timeline;

import java.util.List;

/**
 * A row of blocks, in time order.
 *
 * @param name what the row is, such as "Input 1" or "Tape"
 */
public record Lane(String name, List<Block> blocks) {

  /** Where the last block ends. */
  long end() {
    return blocks.stream().mapToLong(b -> b.start() + b.length()).max().orElse(0);
  }
}

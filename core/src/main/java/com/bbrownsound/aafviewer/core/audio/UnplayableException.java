package com.bbrownsound.aafviewer.core.audio;

import java.io.IOException;

/** Sound that the app cannot play. The message completes "it cannot be played, because". */
final class UnplayableException extends IOException {

  private static final long serialVersionUID = 1L;

  UnplayableException(String reason) {
    super(reason);
  }
}

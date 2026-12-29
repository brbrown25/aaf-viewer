package com.bbrownsound.aafviewer.core;

import java.io.IOException;

/** The file is not an AAF file, or is too damaged to open. The message is fit to show a person. */
public class AafFormatException extends IOException {

  private static final long serialVersionUID = 1L;

  public AafFormatException(String message) {
    super(message);
  }

  public AafFormatException(String message, Throwable cause) {
    super(message, cause);
  }
}

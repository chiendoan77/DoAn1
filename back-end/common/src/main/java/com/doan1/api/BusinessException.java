package com.doan1.api;

/** A rejected operation. Transport adapters choose the response status. */
public class BusinessException extends RuntimeException {
  private final ErrorCode code;

  public BusinessException(ErrorCode code, String message) {
    super(message);
    this.code = code;
  }

  public ErrorCode code() {
    return code;
  }
}

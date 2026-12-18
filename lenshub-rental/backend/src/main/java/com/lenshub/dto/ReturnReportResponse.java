package com.lenshub.dto;

public class ReturnReportResponse {
  private final String from;
  private final String to;
  private final int returnedCount;
  private final int lateCount;
  private final int lateRate;
  private final long revenue;

  public ReturnReportResponse(
      String from,
      String to,
      int returnedCount,
      int lateCount,
      int lateRate,
      long revenue) {
    this.from = from;
    this.to = to;
    this.returnedCount = returnedCount;
    this.lateCount = lateCount;
    this.lateRate = lateRate;
    this.revenue = revenue;
  }

  public String getFrom() {
    return from;
  }

  public String getTo() {
    return to;
  }

  public int getReturnedCount() {
    return returnedCount;
  }

  public int getLateCount() {
    return lateCount;
  }

  public int getLateRate() {
    return lateRate;
  }

  public long getRevenue() {
    return revenue;
  }
}

package com.lenshub.dto;

import com.lenshub.model.Rental;
import com.lenshub.model.RentalExtension;
import java.util.List;

public class ExtendRentalResponse {
  private final Rental rental;
  private final int fee;
  private final List<RentalExtension> history;

  public ExtendRentalResponse(Rental rental, int fee, List<RentalExtension> history) {
    this.rental = rental;
    this.fee = fee;
    this.history = history;
  }

  public Rental getRental() {
    return rental;
  }

  public int getFee() {
    return fee;
  }

  public List<RentalExtension> getHistory() {
    return history;
  }
}

package com.lenshub.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "rental_extensions")
public class RentalExtension {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "rental_id", nullable = false)
  @JsonIgnore
  private Rental rental;

  @Column(name = "rental_id", insertable = false, updatable = false)
  private Long rentalId;

  @Column(name = "previous_end_date", nullable = false)
  private LocalDate previousEndDate;

  @Column(name = "new_end_date", nullable = false)
  private LocalDate newEndDate;

  @Column(name = "added_days", nullable = false)
  private int addedDays;

  @Column(nullable = false)
  private int fee;

  @Column(name = "extended_date", nullable = false)
  private LocalDate extendedDate;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public Rental getRental() {
    return rental;
  }

  public void setRental(Rental rental) {
    this.rental = rental;
    if (rental != null) {
      this.rentalId = rental.getId();
    }
  }

  public Long getRentalId() {
    return rentalId != null ? rentalId : (rental != null ? rental.getId() : null);
  }

  public LocalDate getPreviousEndDate() {
    return previousEndDate;
  }

  public void setPreviousEndDate(LocalDate previousEndDate) {
    this.previousEndDate = previousEndDate;
  }

  public LocalDate getNewEndDate() {
    return newEndDate;
  }

  public void setNewEndDate(LocalDate newEndDate) {
    this.newEndDate = newEndDate;
  }

  public int getAddedDays() {
    return addedDays;
  }

  public void setAddedDays(int addedDays) {
    this.addedDays = addedDays;
  }

  public int getFee() {
    return fee;
  }

  public void setFee(int fee) {
    this.fee = fee;
  }

  public LocalDate getExtendedDate() {
    return extendedDate;
  }

  public void setExtendedDate(LocalDate extendedDate) {
    this.extendedDate = extendedDate;
  }
}

package com.lenshub.controller;

import com.lenshub.dto.CreateRentalRequest;
import com.lenshub.dto.ExtendRentalRequest;
import com.lenshub.dto.ExtendRentalResponse;
import com.lenshub.dto.ReturnRentalRequest;
import com.lenshub.exception.ApiException;
import com.lenshub.model.Rental;
import com.lenshub.model.RentalExtension;
import com.lenshub.service.RentalService;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/rentals")
public class RentalController {
  private final RentalService rentalService;

  public RentalController(RentalService rentalService) {
    this.rentalService = rentalService;
  }

  @GetMapping
  public Map<String, List<Rental>> listRentals(
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String date,
      @RequestParam(required = false) String category,
      @RequestParam(required = false) String type) {
    String effectiveCategory = category;
    if (category != null && !category.isEmpty() && type != null && !type.isEmpty() && !category.equals(type)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Conflicting category and type filters");
    }
    if (effectiveCategory == null || effectiveCategory.isEmpty()) {
      effectiveCategory = type;
    }
    return Map.of("rentals", rentalService.listRentals(status, date, effectiveCategory));
  }

  @PostMapping
  public ResponseEntity<Map<String, Rental>> createRental(@RequestBody CreateRentalRequest request) {
    Rental created = rentalService.createRental(request);
    return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("rental", created));
  }

  @PostMapping("/{id}/pickup")
  public Map<String, Rental> pickupRental(@PathVariable Long id) {
    return Map.of("rental", rentalService.pickupRental(id));
  }

  @PostMapping("/{id}/extend")
  public ExtendRentalResponse extendRental(
      @PathVariable Long id,
      @RequestBody(required = false) ExtendRentalRequest request) {
    return rentalService.extendRental(id, request);
  }

  @GetMapping("/{id}/extensions")
  public Map<String, List<RentalExtension>> getRentalExtensions(@PathVariable Long id) {
    return Map.of("history", rentalService.getRentalExtensions(id));
  }

  @PostMapping("/{id}/return")
  public Map<String, Rental> returnRental(
      @PathVariable Long id,
      @RequestBody(required = false) ReturnRentalRequest request) {
    return Map.of("rental", rentalService.returnRental(id, request));
  }
}

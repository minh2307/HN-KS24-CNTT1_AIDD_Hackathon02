package com.lenshub.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.lenshub.dto.CreateRentalRequest;
import com.lenshub.dto.ExtendRentalRequest;
import com.lenshub.dto.ExtendRentalResponse;
import com.lenshub.dto.ReturnRentalRequest;
import com.lenshub.dto.ReturnReportResponse;
import com.lenshub.exception.ApiException;
import com.lenshub.model.Device;
import com.lenshub.model.DeviceCategory;
import com.lenshub.model.Rental;
import com.lenshub.model.RentalExtension;
import com.lenshub.model.RentalStatus;
import com.lenshub.repository.DeviceRepository;
import com.lenshub.repository.RentalExtensionRepository;
import com.lenshub.repository.RentalRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RentalService {
  public static final int MAX_RENTAL_DAYS = 14;
  public static final int MAX_EXTENSION_COUNT = 2;
  public static final int MAX_EXTENSION_DAYS = 7;
  public static final int TIER1_EXTENSION_DAYS = 3;
  private static final List<RentalStatus> ACTIVE_STATUSES = List.of(RentalStatus.RESERVED, RentalStatus.PICKED_UP);

  private final RentalRepository rentalRepository;
  private final DeviceRepository deviceRepository;
  private final RentalExtensionRepository rentalExtensionRepository;
  private final String configuredToday;

  public RentalService(
      RentalRepository rentalRepository,
      DeviceRepository deviceRepository,
      RentalExtensionRepository rentalExtensionRepository,
      @Value("${lenshub.today:2026-12-21}") String configuredToday) {
    this.rentalRepository = rentalRepository;
    this.deviceRepository = deviceRepository;
    this.rentalExtensionRepository = rentalExtensionRepository;
    this.configuredToday = configuredToday;
  }

  public LocalDate getToday() {
    return LocalDate.parse(configuredToday);
  }

  public LocalDate parseStrictDate(String rawDate, String fieldName) {
    if (rawDate == null || !rawDate.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a valid YYYY-MM-DD date");
    }
    try {
      return LocalDate.parse(rawDate);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " is not a valid calendar date");
    }
  }

  /** Both periods include their first and last day. */
  public static boolean periodsOverlap(LocalDate startA, LocalDate endA, LocalDate startB, LocalDate endB) {
    return !startA.isAfter(endB) && !startB.isAfter(endA);
  }

  public List<Device> listDevices() {
    return deviceRepository.findAllByOrderByIdAsc();
  }

  public List<Rental> listRentals(String statusFilter, String dateFilter, String categoryFilter) {
    RentalStatus status = null;
    if (statusFilter != null && !statusFilter.isEmpty()) {
      try {
        status = RentalStatus.valueOf(statusFilter);
      } catch (IllegalArgumentException ex) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid status filter");
      }
    }

    DeviceCategory category = null;
    if (categoryFilter != null && !categoryFilter.isEmpty()) {
      try {
        category = DeviceCategory.valueOf(categoryFilter);
      } catch (IllegalArgumentException ex) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid device category filter");
      }
    }

    LocalDate targetDate = null;
    if (dateFilter != null && !dateFilter.isEmpty()) {
      targetDate = parseStrictDate(dateFilter, "date");
    }

    List<Rental> rentals = rentalRepository.findAllByOrderByIdAsc();
    if (status != null) {
      final RentalStatus targetStatus = status;
      rentals = rentals.stream().filter(r -> r.getStatus() == targetStatus).toList();
    }
    if (category != null) {
      final DeviceCategory targetCategory = category;
      rentals = rentals.stream()
          .filter(r -> r.getDevice() != null && r.getDevice().getCategory() == targetCategory)
          .toList();
    }
    if (targetDate != null) {
      final LocalDate filterDate = targetDate;
      rentals = rentals.stream()
          .filter(r -> !r.getStartDate().isAfter(filterDate) && !r.getEndDate().isBefore(filterDate))
          .toList();
    }
    return rentals;
  }

  public Rental pickupRental(Long rentalId) {
    Rental rental = rentalRepository.findById(rentalId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Rental not found"));
    if (rental.getStatus() != RentalStatus.RESERVED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only RESERVED rentals can be picked up");
    }
    LocalDate today = getToday();
    if (today.isBefore(rental.getStartDate()) || today.isAfter(rental.getEndDate())) {
      throw new ApiException(HttpStatus.CONFLICT, "Pickup is only allowed within the rental period");
    }
    rental.setStatus(RentalStatus.PICKED_UP);
    return rentalRepository.save(rental);
  }

  private int roundVnd(BigDecimal amount) {
    return amount.setScale(0, RoundingMode.HALF_UP).intValueExact();
  }

  private boolean hasConflict(Long deviceId, LocalDate start, LocalDate end) {
    return hasConflict(deviceId, null, start, end);
  }

  private boolean hasConflict(Long deviceId, Long excludeRentalId, LocalDate start, LocalDate end) {
    return rentalRepository.findByDeviceIdAndStatusIn(deviceId, ACTIVE_STATUSES).stream()
        .filter(other -> excludeRentalId == null || !other.getId().equals(excludeRentalId))
        .anyMatch(other -> periodsOverlap(start, end, other.getStartDate(), other.getEndDate()));
  }

  @Transactional
  public ExtendRentalResponse extendRental(Long rentalId, ExtendRentalRequest request) {
    Rental rental = rentalRepository.findById(rentalId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Rental not found"));

    LocalDate newEndDate = parseStrictDate(request == null ? null : request.getNewEndDate(), "newEndDate");

    if (rental.getStatus() != RentalStatus.RESERVED && rental.getStatus() != RentalStatus.PICKED_UP) {
      throw new ApiException(HttpStatus.CONFLICT, "Only RESERVED or PICKED_UP rentals can be extended");
    }
    LocalDate today = getToday();
    if (rental.getEndDate().isBefore(today)) {
      throw new ApiException(HttpStatus.CONFLICT, "Cannot extend an overdue rental");
    }
    if (rental.getExtensionCount() >= MAX_EXTENSION_COUNT) {
      throw new ApiException(HttpStatus.CONFLICT, "Maximum extension limit (2) reached");
    }

    long addedDays = ChronoUnit.DAYS.between(rental.getEndDate(), newEndDate);
    if (addedDays <= 0) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "newEndDate must be after current endDate");
    }
    if (addedDays > MAX_EXTENSION_DAYS) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Each extension can add at most 7 days");
    }

    LocalDate extraStart = rental.getEndDate().plusDays(1);
    if (hasConflict(rental.getDevice().getId(), rental.getId(), extraStart, newEndDate)) {
      throw new ApiException(HttpStatus.CONFLICT, "Device is already rented in the requested extension period");
    }

    int tier1Days = (int) Math.min(addedDays, TIER1_EXTENSION_DAYS);
    int tier2Days = (int) Math.max(0L, addedDays - TIER1_EXTENSION_DAYS);
    BigDecimal dailyRate = BigDecimal.valueOf(rental.getDevice().getDailyRate());
    BigDecimal totalFee = dailyRate.multiply(BigDecimal.valueOf(tier1Days))
        .add(dailyRate.multiply(BigDecimal.valueOf(tier2Days)).multiply(new BigDecimal("0.8")));
    int fee = roundVnd(totalFee);

    LocalDate previousEndDate = rental.getEndDate();
    rental.setEndDate(newEndDate);
    rental.setExtensionCount(rental.getExtensionCount() + 1);
    rental.setExtensionFee(rental.getExtensionFee() + fee);
    Rental saved = rentalRepository.save(rental);

    RentalExtension extension = new RentalExtension();
    extension.setRental(saved);
    extension.setPreviousEndDate(previousEndDate);
    extension.setNewEndDate(newEndDate);
    extension.setAddedDays((int) addedDays);
    extension.setFee(fee);
    extension.setExtendedDate(today);
    rentalExtensionRepository.save(extension);

    List<RentalExtension> history = rentalExtensionRepository.findByRentalIdOrderByIdAsc(rentalId);
    return new ExtendRentalResponse(saved, fee, history);
  }

  public List<RentalExtension> getRentalExtensions(Long rentalId) {
    if (!rentalRepository.existsById(rentalId)) {
      throw new ApiException(HttpStatus.NOT_FOUND, "Rental not found");
    }
    return rentalExtensionRepository.findByRentalIdOrderByIdAsc(rentalId);
  }

  private int parseDamageFee(ReturnRentalRequest request) {
    if (request == null || request.getDamageFee() == null || request.getDamageFee().isNull()) {
      return 0;
    }
    JsonNode node = request.getDamageFee();
    if (!node.isIntegralNumber() || !node.canConvertToInt()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "damageFee must be a non-negative integer");
    }
    int value = node.intValue();
    if (value < 0) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "damageFee must be a non-negative integer");
    }
    return value;
  }

  @Transactional
  public Rental returnRental(Long rentalId, ReturnRentalRequest request) {
    Rental rental = rentalRepository.findById(rentalId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Rental not found"));

    int damageFee = parseDamageFee(request);

    if (rental.getStatus() != RentalStatus.PICKED_UP) {
      throw new ApiException(HttpStatus.CONFLICT, "Only PICKED_UP rentals can be returned");
    }

    LocalDate today = getToday();
    long lateDays = Math.max(0L, ChronoUnit.DAYS.between(rental.getEndDate(), today));
    int lateFee = 0;
    if (lateDays > 0) {
      long tier1Late = Math.min(lateDays, 2L);
      long tier2Late = Math.max(0L, lateDays - 2L);
      BigDecimal dailyRate = BigDecimal.valueOf(rental.getDevice().getDailyRate());
      BigDecimal rawLate = dailyRate.multiply(BigDecimal.valueOf(tier1Late)).multiply(new BigDecimal("0.5"))
          .add(dailyRate.multiply(BigDecimal.valueOf(tier2Late)));
      int rawLateFee = roundVnd(rawLate);
      lateFee = Math.min(rawLateFee, rental.getDeposit());
    }

    long totalDue = (long) lateFee + damageFee;
    int refundAmount = (int) Math.max(0L, rental.getDeposit() - totalDue);
    int extraCharge = (int) Math.max(0L, totalDue - rental.getDeposit());

    rental.setLateFee(lateFee);
    rental.setDamageFee(damageFee);
    rental.setRefundAmount(refundAmount);
    rental.setExtraCharge(extraCharge);
    rental.setStatus(RentalStatus.RETURNED);
    rental.setReturnedDate(today);
    return rentalRepository.save(rental);
  }

  public ReturnReportResponse getReturnReport(String fromRaw, String toRaw) {
    LocalDate from = parseStrictDate(fromRaw, "from");
    LocalDate to = parseStrictDate(toRaw, "to");
    if (from.isAfter(to)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "from must not be after to");
    }

    List<Rental> returned = rentalRepository.findByStatusAndReturnedDateBetweenOrderByIdAsc(
        RentalStatus.RETURNED, from, to);
    int returnedCount = returned.size();
    int lateCount = (int) returned.stream()
        .filter(r -> r.getReturnedDate() != null && r.getReturnedDate().isAfter(r.getEndDate()))
        .count();
    int lateRate = returnedCount == 0
        ? 0
        : BigDecimal.valueOf(lateCount)
            .multiply(BigDecimal.valueOf(100))
            .divide(BigDecimal.valueOf(returnedCount), 0, RoundingMode.HALF_UP)
            .intValueExact();
    long revenue = returned.stream()
        .mapToLong(r -> (long) r.getRentalFee() + r.getExtensionFee() + r.getLateFee() + r.getDamageFee())
        .sum();
    return new ReturnReportResponse(from.toString(), to.toString(), returnedCount, lateCount, lateRate, revenue);
  }

  public Rental createRental(CreateRentalRequest request) {
    if (request == null || request.getCustomerName() == null || request.getCustomerName().isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "customerName is required");
    }
    if (request.getDeviceId() == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "deviceId is required");
    }
    Device device = deviceRepository.findById(request.getDeviceId())
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Device not found"));
    LocalDate startDate = parseStrictDate(request.getStartDate(), "startDate");
    LocalDate endDate = parseStrictDate(request.getEndDate(), "endDate");
    if (startDate.isBefore(getToday())) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "startDate cannot be in the past");
    }
    if (endDate.isBefore(startDate)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "endDate cannot be before startDate");
    }
    long days = ChronoUnit.DAYS.between(startDate, endDate) + 1;
    if (days > MAX_RENTAL_DAYS) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "A rental lasts at most 14 days");
    }
    if (hasConflict(device.getId(), startDate, endDate)) {
      throw new ApiException(HttpStatus.CONFLICT, "Device is already rented in this period");
    }

    Rental rental = new Rental();
    rental.setDevice(device);
    rental.setCustomerName(request.getCustomerName().trim());
    rental.setStartDate(startDate);
    rental.setEndDate(endDate);
    rental.setRentalFee((int) days * device.getDailyRate());
    rental.setDeposit(device.getDeposit());
    rental.setStatus(RentalStatus.RESERVED);
    return rentalRepository.save(rental);
  }
}

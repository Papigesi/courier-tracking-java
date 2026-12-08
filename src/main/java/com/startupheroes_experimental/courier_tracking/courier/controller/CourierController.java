package com.startupheroes_experimental.courier_tracking.courier.controller;

import com.startupheroes_experimental.courier_tracking.courier.dto.CourierRequestDto;
import com.startupheroes_experimental.courier_tracking.courier.dto.CourierResponseDto;
import com.startupheroes_experimental.courier_tracking.courier.dto.Geolocation;
import com.startupheroes_experimental.courier_tracking.courier.service.CourierService;
import io.micrometer.core.instrument.MeterRegistry;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;


@RestController
@RequestMapping("/api/couriers")
@Tag(name = "Couriers", description = "Courier tracking operations")
@SecurityRequirement(name = "bearerAuth")
public class CourierController {

    private final CourierService courierService;

    public CourierController(MeterRegistry registry, CourierService courierService) {
        this.courierService = courierService;
    }

    @Operation(
            summary = "Submit courier location",
            description = """
                Admins can submit locations for any courier.
                Couriers can only submit their own locations.
                Duplicate locations are ignored.
                """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Location accepted"),
            @ApiResponse(responseCode = "400", description = "Invalid request"),
            @ApiResponse(responseCode = "401", description = "Unauthorized"),
            @ApiResponse(responseCode = "403", description = "Access denied"),
            @ApiResponse(responseCode = "404", description = "Courier not found")
    })
    @PostMapping("/courier-locations")
    public ResponseEntity<Void> streamData(@Valid @RequestBody Geolocation geolocation) {
        courierService.processCourier(geolocation);
        return ResponseEntity.noContent().build();
    }

    @PostMapping
    public ResponseEntity<CourierResponseDto> addCourier(@Valid @RequestBody CourierRequestDto courierDto) {
        CourierResponseDto savedCourier = courierService.save(courierDto);
        return ResponseEntity.status(HttpStatus.CREATED).body(savedCourier);
    }

    @GetMapping("/{courierId}")
    public ResponseEntity<CourierResponseDto> getCourier(@PathVariable Long courierId) {
        CourierResponseDto courier = courierService.getCourierById(courierId);
        return ResponseEntity.ok(courier);
    }

    @GetMapping
    public ResponseEntity<Page<CourierResponseDto>> getAllCouriers(Pageable pageable) {
        Page<CourierResponseDto> couriers = courierService.getAllCouriers(pageable);
        return ResponseEntity.ok(couriers);
    }

    @GetMapping("/{courierId}/courier-total-distance")
    public ResponseEntity<Double> getCourierTotalDistance(@PathVariable Long courierId) {
        Double totalDistance = courierService.getTotalTravelDistance(courierId);
        return ResponseEntity.ok(totalDistance);
    }
}
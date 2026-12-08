package com.startupheroes_experimental.courier_tracking.courier.service;

import com.startupheroes_experimental.courier_tracking.courier.dto.CourierRequestDto;
import com.startupheroes_experimental.courier_tracking.courier.dto.Geolocation;
import com.startupheroes_experimental.courier_tracking.courier.entity.Courier;
import com.startupheroes_experimental.courier_tracking.courier.entity.CourierLocation;
import com.startupheroes_experimental.courier_tracking.courier.event.CourierProximityEvent;
import com.startupheroes_experimental.courier_tracking.courier.repository.CourierLocationRepository;
import com.startupheroes_experimental.courier_tracking.courier.repository.CourierRepository;
import com.startupheroes_experimental.courier_tracking.exception.ResourceNotFoundException;
import com.startupheroes_experimental.courier_tracking.monitoring.CourierMetrics;
import com.startupheroes_experimental.courier_tracking.strategy.DistanceCalculationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;


@ExtendWith(MockitoExtension.class)
class CourierServiceImplTest {

    @Mock
    private CourierRepository courierRepository;

    @Mock
    private CourierLocationRepository courierLocationRepository;

    @Mock
    private DistanceCalculationService calculationService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private CourierMetrics courierMetrics;

    @InjectMocks
    private CourierServiceImpl service;

    private static final Long COURIER_ID = 1L;
    private static final double TOLERANCE = 0.01;

    private static final Instant T1 = Instant.parse("2026-11-30T10:00:00Z");
    private static final Instant T2 = T1.plusSeconds(30);
    private static final Instant T3 = T1.plusSeconds(60);

    @Test
    void shouldProcessInOrderLocation() {
        Courier courier = createCourier(T1, 38.0, 27.0, 100.0);
        Geolocation event = new Geolocation(T2, COURIER_ID, 38.1, 27.1);

        when(courierRepository.findByIdForUpdate(COURIER_ID))
                .thenReturn(Optional.of(courier));

        when(calculationService.calculateDistance(
                38.0, 27.0, 38.1, 27.1))
                .thenReturn(150.0);

        service.processCourier(event);

        assertEquals(250.0, courier.getTotalTravelDistance(), TOLERANCE);
        assertEquals(38.1, courier.getLastLat(), TOLERANCE);
        assertEquals(27.1, courier.getLastLng(), TOLERANCE);
        assertEquals(T2, courier.getLastTime());

        verify(courierLocationRepository).save(any(CourierLocation.class));
        verify(eventPublisher).publishEvent(any(CourierProximityEvent.class));
    }

    @Test
    void shouldCorrectDistanceForOutOfOrderLocation() {
        Courier courier = createCourier(T3, 38.2, 27.2, 500.0);
        Geolocation event = new Geolocation(T2, COURIER_ID, 38.1, 27.1);

        CourierLocation prev = createLocation(courier, T1, 38.0, 27.0);
        CourierLocation next = createLocation(courier, T3, 38.2, 27.2);

        when(courierRepository.findByIdForUpdate(COURIER_ID))
                .thenReturn(Optional.of(courier));

        when(courierLocationRepository.findPreviousLocation(COURIER_ID, T2))
                .thenReturn(Optional.of(prev));

        when(courierLocationRepository.findNextLocation(COURIER_ID, T2))
                .thenReturn(Optional.of(next));

        when(calculationService.calculateDistance(
                38.0, 27.0, 38.1, 27.1)).thenReturn(120.0);

        when(calculationService.calculateDistance(
                38.2, 27.2, 38.1, 27.1)).thenReturn(130.0);

        when(calculationService.calculateDistance(
                38.0, 27.0, 38.2, 27.2)).thenReturn(200.0);

        service.processCourier(event);

        // 500 + 120 + 130 - 200 = 550
        assertEquals(550.0, courier.getTotalTravelDistance(), TOLERANCE);

        // Last known location must remain unchanged.
        assertEquals(T3, courier.getLastTime());
        assertEquals(38.2, courier.getLastLat(), TOLERANCE);
        assertEquals(27.2, courier.getLastLng(), TOLERANCE);

        verify(courierLocationRepository).save(any(CourierLocation.class));

        ArgumentCaptor<CourierProximityEvent> captor =
                ArgumentCaptor.forClass(CourierProximityEvent.class);

        verify(eventPublisher).publishEvent(captor.capture());

        CourierProximityEvent publishedEvent = captor.getValue();

        assertEquals(COURIER_ID, publishedEvent.courierId());
        assertEquals(T2, publishedEvent.recordedAt());
        assertEquals(38.1, publishedEvent.lat(), TOLERANCE);
        assertEquals(27.1, publishedEvent.lng(), TOLERANCE);
    }

    @Test
    void shouldProcessOldestLocation() {
        Courier courier = createCourier(T2, 38.1, 27.1, 200.0);
        Geolocation event = new Geolocation(T1, COURIER_ID, 38.0, 27.0);

        CourierLocation next = createLocation(courier, T2, 38.1, 27.1);

        when(courierRepository.findByIdForUpdate(COURIER_ID))
                .thenReturn(Optional.of(courier));

        when(courierLocationRepository.findPreviousLocation(COURIER_ID, T1))
                .thenReturn(Optional.empty());

        when(courierLocationRepository.findNextLocation(COURIER_ID, T1))
                .thenReturn(Optional.of(next));

        when(calculationService.calculateDistance(
                38.1, 27.1, 38.0, 27.0)).thenReturn(100.0);

        service.processCourier(event);

        assertEquals(300.0, courier.getTotalTravelDistance(), TOLERANCE);
        assertEquals(T2, courier.getLastTime());

        verify(courierLocationRepository).save(any(CourierLocation.class));
    }

    @Test
    void shouldProcessFirstLocationWithoutCalculatingDistance() {
        Courier courier = createCourier(null, 38.0, 27.0, 0.0);
        Geolocation event = new Geolocation(T1, COURIER_ID, 38.1, 27.1);

        when(courierRepository.findByIdForUpdate(COURIER_ID))
                .thenReturn(Optional.of(courier));

        service.processCourier(event);

        assertEquals(0.0, courier.getTotalTravelDistance(), TOLERANCE);
        assertEquals(T1, courier.getLastTime());
        assertEquals(38.1, courier.getLastLat(), TOLERANCE);
        assertEquals(27.1, courier.getLastLng(), TOLERANCE);

        verifyNoInteractions(calculationService);
        verify(courierLocationRepository).save(any(CourierLocation.class));
        verify(eventPublisher).publishEvent(any(CourierProximityEvent.class));
    }

    @Test
    void shouldIgnoreDuplicateLocation() {
        Courier courier = createCourier(T1, 38.0, 27.0, 100.0);
        Geolocation event = new Geolocation(T1, COURIER_ID, 38.0, 27.0);

        when(courierRepository.findByIdForUpdate(COURIER_ID))
                .thenReturn(Optional.of(courier));

        when(courierLocationRepository
                .existsByCourier_CourierIdAndRecordedAt(COURIER_ID, T1))
                .thenReturn(true);

        service.processCourier(event);

        assertEquals(100.0, courier.getTotalTravelDistance(), TOLERANCE);
        assertEquals(T1, courier.getLastTime());

        verify(courierLocationRepository, never())
                .save(any(CourierLocation.class));

        verifyNoInteractions(calculationService, eventPublisher);
    }

    @Test
    void shouldThrowExceptionWhenCourierNotFound() {
        Geolocation event = new Geolocation(T1, COURIER_ID, 38.0, 27.0);

        when(courierRepository.findByIdForUpdate(COURIER_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class, () -> service.processCourier(event)
        );

        verifyNoInteractions(
                courierLocationRepository, calculationService, eventPublisher
        );
    }

    @Test
    void shouldSaveCourierWithInitialLocation() {
        CourierRequestDto dto =
                new CourierRequestDto("Test Courier", 38.0, 27.0);

        when(courierRepository.save(any(Courier.class)))
                .thenAnswer(invocation -> {
                    Courier courier = invocation.getArgument(0);
                    courier.setCourierId(COURIER_ID);
                    return courier;
                });

        service.save(dto);

        ArgumentCaptor<Courier> courierCaptor =
                ArgumentCaptor.forClass(Courier.class);

        ArgumentCaptor<CourierLocation> locationCaptor =
                ArgumentCaptor.forClass(CourierLocation.class);

        verify(courierRepository).save(courierCaptor.capture());
        verify(courierLocationRepository).save(locationCaptor.capture());

        Courier courier = courierCaptor.getValue();
        CourierLocation location = locationCaptor.getValue();

        assertEquals("Test Courier", courier.getFullName());
        assertEquals(0.0, courier.getTotalTravelDistance(), TOLERANCE);
        assertSame(courier, location.getCourier());
        assertEquals(38.0, location.getLat(), TOLERANCE);
        assertEquals(27.0, location.getLng(), TOLERANCE);
        assertNotNull(location.getRecordedAt());
        assertEquals(courier.getLastTime(), location.getRecordedAt());

        ArgumentCaptor<CourierProximityEvent> eventCaptor =
                ArgumentCaptor.forClass(CourierProximityEvent.class);

        verify(eventPublisher).publishEvent(eventCaptor.capture());

        CourierProximityEvent event = eventCaptor.getValue();

        assertEquals(COURIER_ID, event.courierId());
        assertEquals(courier.getLastTime(), event.recordedAt());
        assertEquals(38.0, event.lat(), TOLERANCE);
        assertEquals(27.0, event.lng(), TOLERANCE);
    }

    @Test
    void shouldReturnTotalTravelDistance() {
        Courier courier = createCourier(T1, 38.0, 27.0, 750.0);

        when(courierRepository.findById(COURIER_ID))
                .thenReturn(Optional.of(courier));

        assertEquals(
                750.0, service.getTotalTravelDistance(COURIER_ID), TOLERANCE
        );
    }

    // Helper methods
    private Courier createCourier(Instant time, double lat, double lng, double distance) {
        return Courier.builder()
                .courierId(COURIER_ID)
                .fullName("Test Courier")
                .lastTime(time)
                .lastLat(lat)
                .lastLng(lng)
                .totalTravelDistance(distance)
                .build();
    }

    private CourierLocation createLocation(Courier courier, Instant time, double lat, double lng) {
        return CourierLocation.builder()
                .courier(courier)
                .recordedAt(time)
                .lat(lat)
                .lng(lng)
                .build();
    }
}

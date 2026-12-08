package com.startupheroes_experimental.courier_tracking.store.service;

import com.startupheroes_experimental.courier_tracking.courier.entity.Courier;
import com.startupheroes_experimental.courier_tracking.courier.entity.CourierLocation;
import com.startupheroes_experimental.courier_tracking.courier.event.CourierProximityEvent;
import com.startupheroes_experimental.courier_tracking.courier.repository.CourierLocationRepository;
import com.startupheroes_experimental.courier_tracking.courier.repository.CourierRepository;
import com.startupheroes_experimental.courier_tracking.monitoring.StoreMetrics;
import com.startupheroes_experimental.courier_tracking.store.entity.Store;
import com.startupheroes_experimental.courier_tracking.store.entity.StoreVisitation;
import com.startupheroes_experimental.courier_tracking.store.event.StoreVisitationEvent;
import com.startupheroes_experimental.courier_tracking.store.repository.StoreVisitationRepository;
import com.startupheroes_experimental.courier_tracking.strategy.DistanceCalculationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;


@ExtendWith(MockitoExtension.class)
class StoreVisitationServiceImplTest {

    @Mock
    private StoreService storeService;

    @Mock
    private StoreVisitationRepository storeVisitRepository;

    @Mock
    private DistanceCalculationService calculationService;

    @Mock
    private CourierRepository courierRepository;

    @Mock
    private CourierLocationRepository courierLocationRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private StoreMetrics storeMetrics;

    @InjectMocks
    private StoreVisitationServiceImpl service;

    private static final Long COURIER_ID = 1L;
    private static final Long STORE_ID = 10L;

    private static final Instant TIME = Instant.parse("2026-11-30T10:00:00Z");

    private Store store;
    private Courier courier;
    private CourierProximityEvent event;

    @BeforeEach
    void setUp() {
        store = Store.builder()
                .storeId(STORE_ID)
                .storeName("Migros")
                .storeLat(38.0)
                .storeLng(27.0)
                .build();

        courier = Courier.builder()
                .courierId(COURIER_ID)
                .build();

        event = CourierProximityEvent.builder()
                .courierId(COURIER_ID)
                .recordedAt(TIME)
                .lat(38.001)
                .lng(27.001)
                .build();

        when(storeService.findAll()).thenReturn(List.of(store));
    }

    @Test
    void shouldNotRecordVisitWhenOutsideRadius() {
        mockCurrentDistance(100.01);

        service.checkStoreProximity(event);

        verifyNoInteractions(storeVisitRepository);
        assertNoVisitRecorded();
    }

    @ParameterizedTest
    @ValueSource(doubles = {50.0, 100.0})
    void shouldRecordFirstLocationInsideRadius(double distance) {
        mockCurrentDistance(distance);

        when(courierLocationRepository.findPreviousLocation(COURIER_ID, TIME))
                .thenReturn(Optional.empty());

        mockNoPreviousVisit();
        processAndAssertVisitRecorded();
    }

    @Test
    void shouldRecordVisitWhenEnteringFromOutside() {
        mockCurrentDistance(50.0);
        mockPreviousDistance(150.0);
        mockNoPreviousVisit();

        processAndAssertVisitRecorded();
    }

    @ParameterizedTest
    @ValueSource(doubles = {50.0, 100.0})
    void shouldNotRecordVisitWhenAlreadyInsideRadius(double previousDistance) {

        mockCurrentDistance(40.0);
        mockPreviousDistance(previousDistance);

        service.checkStoreProximity(event);

        verifyNoInteractions(storeVisitRepository);
        assertNoVisitRecorded();
    }

    @ParameterizedTest
    @CsvSource({
            "59, false",
            "60, true",
            "61, true"
    })
    void shouldRespectReentryInterval(long elapsedSeconds, boolean visitAllowed) {

        mockCurrentDistance(50.0);
        mockPreviousDistance(150.0);

        StoreVisitation lastVisit = StoreVisitation.builder()
                .courier(courier)
                .store(store)
                .visitedTime(TIME.minusSeconds(elapsedSeconds))
                .build();

        when(storeVisitRepository.findLastVisit(COURIER_ID, STORE_ID, TIME))
                .thenReturn(Optional.of(lastVisit));

        if (visitAllowed) {
            processAndAssertVisitRecorded();
        } else {
            service.checkStoreProximity(event);
            assertNoVisitRecorded();
        }
    }

    // Helper methods
    private void mockCurrentDistance(double distance) {
        when(calculationService.calculateDistance(
                event.lat(), event.lng(),
                store.getStoreLat(), store.getStoreLng()))
                .thenReturn(distance);
    }

    private void mockPreviousDistance(double distance) {
        CourierLocation previous = CourierLocation.builder()
                .courier(courier)
                .recordedAt(TIME.minusSeconds(10))
                .lat(38.002)
                .lng(27.002)
                .build();

        when(courierLocationRepository.findPreviousLocation(COURIER_ID, TIME))
                .thenReturn(Optional.of(previous));

        when(calculationService.calculateDistance(
                previous.getLat(), previous.getLng(), store.getStoreLat(), store.getStoreLng()))
                .thenReturn(distance);
    }

    private void mockNoPreviousVisit() {
        when(storeVisitRepository.findLastVisit(COURIER_ID, STORE_ID, TIME))
                .thenReturn(Optional.empty());
    }

    private void assertNoVisitRecorded() {
        verify(storeVisitRepository, never()).save(any(StoreVisitation.class));

        verifyNoInteractions(courierRepository, eventPublisher);
    }

    private void processAndAssertVisitRecorded() {
        when(courierRepository.getReferenceById(COURIER_ID)).thenReturn(courier);

        service.checkStoreProximity(event);

        ArgumentCaptor<StoreVisitation> visitCaptor = ArgumentCaptor.forClass(StoreVisitation.class);

        ArgumentCaptor<StoreVisitationEvent> eventCaptor = ArgumentCaptor.forClass(StoreVisitationEvent.class);

        verify(storeVisitRepository).save(visitCaptor.capture());
        verify(eventPublisher).publishEvent(eventCaptor.capture());

        StoreVisitation visit = visitCaptor.getValue();

        assertSame(courier, visit.getCourier());
        assertSame(store, visit.getStore());
        assertEquals(event.lat(), visit.getVisitedLat(), 0.01);
        assertEquals(event.lng(), visit.getVisitedLng(), 0.01);
        assertEquals(TIME, visit.getVisitedTime());

        StoreVisitationEvent publishedEvent = eventCaptor.getValue();

        assertEquals(COURIER_ID, publishedEvent.courierId());
        assertEquals(STORE_ID, publishedEvent.storeId());
        assertEquals("Migros", publishedEvent.storeName());
        assertEquals(TIME, publishedEvent.visitedTime());
    }
}

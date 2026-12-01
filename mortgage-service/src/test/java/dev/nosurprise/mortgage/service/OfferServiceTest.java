package dev.nosurprise.mortgage.service;

import dev.nosurprise.mortgage.domain.OfferDocument;
import dev.nosurprise.mortgage.repository.OfferRepository;
import dev.nosurprise.mortgage.web.dto.CreateOfferRequest;
import dev.nosurprise.mortgage.web.dto.UpdateOfferRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OfferServiceTest {

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }

    @Mock
    private OfferRepository repository;

    @Mock
    private ScenarioService scenarioService;

    @Mock
    private OutboxService outboxService;

    @InjectMocks
    private OfferService service;

    @Test
    void getActiveOffersShouldReturnActiveOffers() {
        OfferDocument offer = new OfferDocument(
                "offer-1", "Bank A", "Product A",
                money("9.50"), money("0.50"), money("100000"), money("10000000"),
                1, 30, true, false
        );

        when(repository.findByActiveTrue()).thenReturn(List.of(offer));

        List<OfferDocument> offers = service.getActiveOffers();

        assertThat(offers).hasSize(1);
        assertThat(offers.get(0).getOfferId()).isEqualTo("offer-1");
        assertThat(offers.get(0).isActive()).isTrue();
    }

    @Test
    void getAllOffersShouldReturnPage() {
        OfferDocument offer = new OfferDocument(
                "offer-1", "Bank A", "Product A",
                money("9.50"), money("0.50"), money("100000"), money("10000000"),
                1, 30, true, false
        );
        Page<OfferDocument> page = new PageImpl<>(List.of(offer), PageRequest.of(0, 20), 1);

        when(repository.findAll(any(PageRequest.class))).thenReturn(page);

        Page<OfferDocument> result = service.getAllOffers(PageRequest.of(0, 20));

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getTotalElements()).isEqualTo(1);
    }

    @Test
    void createShouldSaveAndReturnOffer() {
        CreateOfferRequest request = new CreateOfferRequest(
                "Bank A", "Product A",
                money("9.50"), money("0.50"),
                money("100000"), money("10000000"),
                1, 30, true, false
        );

        when(repository.save(any(OfferDocument.class))).thenAnswer(inv -> {
            OfferDocument doc = inv.getArgument(0);
            doc.setId(UUID.randomUUID().toString());
            return doc;
        });

        OfferDocument offer = service.create(request);

        assertThat(offer.getBankName()).isEqualTo("Bank A");
        assertThat(offer.getProductName()).isEqualTo("Product A");
        assertThat(offer.getBaseRate()).isEqualByComparingTo("9.50");
        assertThat(offer.getMargin()).isEqualByComparingTo("0.50");
        assertThat(offer.isActive()).isTrue();
        assertThat(offer.getCreatedAt()).isNotNull();
        verify(repository).save(any(OfferDocument.class));
    }

    @Test
    void updateShouldChangeRateAndPublishEvent() {
        String offerId = "offer-1";
        OfferDocument existing = new OfferDocument(
                offerId, "Bank A", "Product A",
                money("9.50"), money("0.50"), money("100000"), money("10000000"),
                1, 30, true, false
        );
        existing.setId("internal-id");
        existing.setCreatedAt(Instant.now());
        existing.setUpdatedAt(Instant.now());

        UpdateOfferRequest request = new UpdateOfferRequest(
                null, null, money("10.00"), null,
                money("100000"), money("10000000"),
                1, 30, null, null
        );

        when(repository.findByOfferId(offerId)).thenReturn(Optional.of(existing));
        when(repository.save(any(OfferDocument.class))).thenAnswer(inv -> inv.getArgument(0));

        OfferDocument updated = service.update(offerId, request);

        assertThat(updated.getBaseRate()).isEqualByComparingTo("10.00");
        // Rate changed from 10.00 (9.50+0.50) to 10.50 (10.00+0.50), event should be published
        verify(outboxService).save(any(dev.nosurprise.mortgage.domain.OutboxEvent.class));
    }

    @Test
    void updateWithoutRateChangeShouldNotPublishEvent() {
        String offerId = "offer-1";
        OfferDocument existing = new OfferDocument(
                offerId, "Bank A", "Product A",
                money("9.50"), money("0.50"), money("100000"), money("10000000"),
                1, 30, true, false
        );
        existing.setId("internal-id");
        existing.setCreatedAt(Instant.now());
        existing.setUpdatedAt(Instant.now());

        UpdateOfferRequest request = new UpdateOfferRequest(
                null, null, null, null,
                money("200000"), null,
                1, 30, null, null
        );

        when(repository.findByOfferId(offerId)).thenReturn(Optional.of(existing));
        when(repository.save(any(OfferDocument.class))).thenAnswer(inv -> inv.getArgument(0));

        service.update(offerId, request);

        // Rate didn't change (9.50+0.50 = 10.00 still), no event published
        verify(outboxService, org.mockito.Mockito.never()).save(any(dev.nosurprise.mortgage.domain.OutboxEvent.class));
    }

    @Test
    void deleteShouldRemoveOffer() {
        service.delete("offer-1");

        verify(repository).deleteById("offer-1");
    }

    @Test
    void updateShouldThrowWhenOfferNotFound() {
        when(repository.findByOfferId("unknown")).thenReturn(Optional.empty());

        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                service.update("unknown", new UpdateOfferRequest(null, null, null, null, null, null, 1, 30, null, null)))
                .isInstanceOf(OfferNotFoundException.class);
    }
}

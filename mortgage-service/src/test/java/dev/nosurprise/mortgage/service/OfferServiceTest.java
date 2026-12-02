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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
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

    private OfferDocument offer(String offerId) {
        return new OfferDocument(offerId, "Bank A", money("9.50"), money("10"), 360, true);
    }

    @Test
    void getActiveOffersShouldReturnActiveOffers() {
        when(repository.findByActiveTrue()).thenReturn(List.of(offer("offer-1")));

        List<OfferDocument> offers = service.getActiveOffers();

        assertThat(offers).hasSize(1);
        assertThat(offers.get(0).getOfferId()).isEqualTo("offer-1");
        assertThat(offers.get(0).isActive()).isTrue();
    }

    @Test
    void getAllOffersShouldReturnList() {
        when(repository.findAll()).thenReturn(List.of(offer("offer-1")));

        List<OfferDocument> result = service.getAllOffers();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getOfferId()).isEqualTo("offer-1");
    }

    @Test
    void createShouldSaveAndReturnOffer() {
        CreateOfferRequest request = new CreateOfferRequest(
                "Bank A", money("9.50"), money("10"), 360, true);
        when(repository.save(any(OfferDocument.class))).thenAnswer(inv -> {
            OfferDocument doc = inv.getArgument(0);
            doc.setId(UUID.randomUUID().toString());
            return doc;
        });

        OfferDocument created = service.create(request);

        assertThat(created.getBankName()).isEqualTo("Bank A");
        assertThat(created.getRate()).isEqualByComparingTo("9.50");
        assertThat(created.getMinDownPaymentPercent()).isEqualByComparingTo("10");
        assertThat(created.getMaxTermMonths()).isEqualTo(360);
        assertThat(created.isActive()).isTrue();
        assertThat(created.getCreatedAt()).isNotNull();
        verify(repository).save(any(OfferDocument.class));
    }

    @Test
    void updateShouldChangeRateAndPublishEvent() {
        String offerId = "offer-1";
        OfferDocument existing = offer(offerId);
        existing.setId("internal-id");
        existing.setCreatedAt(Instant.now());
        existing.setUpdatedAt(Instant.now());
        when(repository.findByOfferId(offerId)).thenReturn(Optional.of(existing));
        when(repository.save(any(OfferDocument.class))).thenAnswer(inv -> inv.getArgument(0));

        OfferDocument updated = service.update(offerId,
                new UpdateOfferRequest(null, money("10.00"), null, null, null));

        assertThat(updated.getRate()).isEqualByComparingTo("10.00");
        verify(outboxService).save(any(dev.nosurprise.mortgage.domain.OutboxEvent.class));
    }

    @Test
    void updateWithoutRateChangeShouldNotPublishEvent() {
        String offerId = "offer-1";
        OfferDocument existing = offer(offerId);
        when(repository.findByOfferId(offerId)).thenReturn(Optional.of(existing));
        when(repository.save(any(OfferDocument.class))).thenAnswer(inv -> inv.getArgument(0));

        service.update(offerId,
                new UpdateOfferRequest(null, null, money("20"), null, null));

        verify(outboxService, never()).save(any(dev.nosurprise.mortgage.domain.OutboxEvent.class));
    }

    @Test
    void deleteShouldRemoveOffer() {
        OfferDocument existing = offer("offer-1");
        when(repository.findByOfferId("offer-1")).thenReturn(Optional.of(existing));

        service.delete("offer-1");

        verify(repository).delete(existing);
    }

    @Test
    void updateShouldThrowWhenOfferNotFound() {
        when(repository.findByOfferId("unknown")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update("unknown",
                new UpdateOfferRequest(null, null, null, null, null)))
                .isInstanceOf(OfferNotFoundException.class);
    }
}

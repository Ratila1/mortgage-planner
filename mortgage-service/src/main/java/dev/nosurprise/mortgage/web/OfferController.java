package dev.nosurprise.mortgage.web;

import dev.nosurprise.mortgage.domain.OfferDocument;
import dev.nosurprise.mortgage.service.OfferService;
import dev.nosurprise.mortgage.web.dto.CreateOfferRequest;
import dev.nosurprise.mortgage.web.dto.OfferResponse;
import dev.nosurprise.mortgage.web.dto.UpdateOfferRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST API банковских предложений (§Этап C).
 * Контекст /mortgage → полные пути:
 *   GET /mortgage/api/offers — список активных офферов (публичный)
 *   GET /mortgage/api/admin/offers — админ: список всех офферов с пагинацией
 *   POST /mortgage/api/admin/offers — админ: создать оффер
 *   PUT /mortgage/api/admin/offers/{offerId} — админ: обновить оффер
 *   DELETE /mortgage/api/admin/offers/{offerId} — админ: удалить оффер
 */
@RestController
@RequestMapping("/api")
public class OfferController {

    private final OfferService offerService;

    public OfferController(OfferService offerService) {
        this.offerService = offerService;
    }

    @GetMapping("/offers")
    public List<OfferResponse> getActiveOffers() {
        return offerService.getActiveOffers().stream()
                .map(this::toResponse)
                .toList();
    }

    @GetMapping("/admin/offers")
    @PreAuthorize("hasRole('ADMIN')")
    public Page<OfferResponse> getAllOffers(
            @PageableDefault(size = 20) Pageable pageable) {
        return offerService.getAllOffers(pageable).map(this::toResponse);
    }

    @PostMapping("/admin/offers")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<OfferResponse> create(
            @Valid @RequestBody CreateOfferRequest request) {
        OfferDocument doc = offerService.create(request);
        return ResponseEntity.ok(toResponse(doc));
    }

    @PutMapping("/admin/offers/{offerId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<OfferResponse> update(
            @PathVariable String offerId,
            @Valid @RequestBody UpdateOfferRequest request) {
        OfferDocument doc = offerService.update(offerId, request);
        return ResponseEntity.ok(toResponse(doc));
    }

    @DeleteMapping("/admin/offers/{offerId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable String offerId) {
        offerService.delete(offerId);
        return ResponseEntity.noContent().build();
    }

    private OfferResponse toResponse(OfferDocument doc) {
        return new OfferResponse(
                doc.getOfferId(), doc.getBankName(), doc.getProductName(),
                doc.getBaseRate(), doc.getMargin(), doc.getMinAmount(), doc.getMaxAmount(),
                doc.getMinYears(), doc.getMaxYears(), doc.isActive(), doc.isSpecial()
        );
    }
}
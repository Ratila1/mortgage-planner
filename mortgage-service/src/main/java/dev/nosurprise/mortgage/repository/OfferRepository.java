package dev.nosurprise.mortgage.repository;

import dev.nosurprise.mortgage.domain.OfferDocument;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

/** Репозиторий банковских предложений. */
public interface OfferRepository extends MongoRepository<OfferDocument, String> {

    Optional<OfferDocument> findByOfferId(String offerId);

    List<OfferDocument> findByActiveTrue();

    Page<OfferDocument> findAll(Pageable pageable);

    List<OfferDocument> findByBankName(String bankName);

    boolean existsByOfferId(String offerId);
}
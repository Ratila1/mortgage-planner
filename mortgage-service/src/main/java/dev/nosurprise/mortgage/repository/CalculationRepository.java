package dev.nosurprise.mortgage.repository;

import dev.nosurprise.mortgage.domain.CalculationDocument;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

/** Репозиторий расчётов ипотеки. */
public interface CalculationRepository extends MongoRepository<CalculationDocument, String> {

    Optional<CalculationDocument> findByCalcId(String calcId);

    Optional<CalculationDocument> findByCalcIdAndUserId(String calcId, String userId);

    List<CalculationDocument> findByOfferId(String offerId);

    Page<CalculationDocument> findByUserId(String userId, org.springframework.data.domain.Pageable pageable);

    boolean existsByCalcId(String calcId);
}
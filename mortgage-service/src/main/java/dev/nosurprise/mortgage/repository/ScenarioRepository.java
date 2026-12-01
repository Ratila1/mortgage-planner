package dev.nosurprise.mortgage.repository;

import dev.nosurprise.mortgage.domain.ScenarioDocument;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

/** Репозиторий сценариев ипотеки. */
public interface ScenarioRepository extends MongoRepository<ScenarioDocument, String> {

    Optional<ScenarioDocument> findByScenarioId(String scenarioId);

    Optional<ScenarioDocument> findByScenarioIdAndUserId(String scenarioId, String userId);

    List<ScenarioDocument> findByCalcId(String calcId);

    Page<ScenarioDocument> findByUserId(String userId, Pageable pageable);

    List<ScenarioDocument> findByUserId(String userId);

    List<ScenarioDocument> findByUserIdAndCalcId(String userId, String calcId);

    boolean existsByScenarioId(String scenarioId);
}
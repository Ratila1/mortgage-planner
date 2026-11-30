-- Scoring pipeline for load clients (last 30 minutes):
-- monolith -> outbox -> RabbitMQ -> credit-policy (+ blacklist-service) -> RabbitMQ -> monolith.
WITH runs AS (
    SELECT a.scoring_status,
           extract(epoch FROM (a.scoring_completed_at - a.scoring_requested_at)) * 1000 AS ms,
           a.scoring_requested_at,
           a.scoring_completed_at
    FROM loan_applications a
             JOIN users u ON u.id = a.user_id
    WHERE u.email LIKE 'load%@load.local'
      AND a.created_at > now() - interval '30 minutes'
    )
SELECT count(*)                                                        AS total,
       count(*) FILTER (WHERE scoring_status = 'COMPLETED')           AS completed,
    count(*) FILTER (WHERE scoring_status = 'PENDING')             AS still_pending,
    round(percentile_cont(0.50) WITHIN GROUP (ORDER BY ms)::numeric) AS p50_ms,
       round(percentile_cont(0.95) WITHIN GROUP (ORDER BY ms)::numeric) AS p95_ms,
       round(max(ms)::numeric)                                        AS max_ms,
       round(extract(epoch FROM (max(scoring_completed_at) - min(scoring_requested_at)))::numeric, 1)
           AS drain_seconds,
       round((count(*) FILTER (WHERE scoring_status = 'COMPLETED')
              / nullif(extract(epoch FROM (max(scoring_completed_at) - min(scoring_requested_at))), 0))::numeric, 1)
           AS scored_per_second
FROM runs;
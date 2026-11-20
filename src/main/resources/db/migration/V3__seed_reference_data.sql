-- V3: Sample reference data. Facility names are unique (uq_facilities_name).
-- No users are seeded; the first SYSTEM_ADMIN is bootstrapped from environment variables (Phase 5).

INSERT INTO facilities (name, sport_type, location, capacity, opening_time, closing_time, active, restrictions, version, created_at, updated_at)
VALUES
    ('Main Football Ground', 'FOOTBALL', 'Main Sports Complex', 30,
     TIME '06:00:00', TIME '21:00:00', TRUE,
     'Studs or turf shoes only. No bookings during active waterlogging.', 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),

    ('Cricket Ground', 'CRICKET', 'Main Sports Complex', 30,
     TIME '06:00:00', TIME '19:00:00', TRUE,
     'Hard-ball use requires protective gear. Nets are reserved separately.', 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),

    ('Badminton Court 1', 'BADMINTON', 'Indoor Sports Hall', 6,
     TIME '06:00:00', TIME '22:00:00', TRUE,
     'Non-marking indoor shoes only.', 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),

    ('Badminton Court 2', 'BADMINTON', 'Indoor Sports Hall', 6,
     TIME '06:00:00', TIME '22:00:00', TRUE,
     'Non-marking indoor shoes only.', 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),

    ('Basketball Court', 'BASKETBALL', 'Outdoor Courts', 20,
     TIME '06:00:00', TIME '21:00:00', TRUE,
     'Outdoor court; play may be suspended in wet weather.', 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),

    ('Table Tennis Hall', 'TABLE_TENNIS', 'Indoor Sports Hall', 8,
     TIME '08:00:00', TIME '20:00:00', TRUE,
     'Equipment must be returned to the front desk after use.', 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);
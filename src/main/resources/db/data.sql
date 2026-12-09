-- ---------------------------------------------------------------------------
-- Sample data for local development (dev profile only; never run in prod).
--
-- Idempotent: each row is inserted only if no book with that ISBN exists,
-- so restarting the app does not duplicate the catalogue.
--
-- No user accounts here on purpose. DataSeeder creates admin/manager/user in
-- the dev profile, hashing passwords from app.seed.* at startup. A users row in
-- this file would mean committing a BCrypt hash of a known password.
-- ---------------------------------------------------------------------------

INSERT INTO books (title, author, isbn, created_at, updated_at)
SELECT v.title, v.author, v.isbn, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM (VALUES
    ('Clean Code',                         'Robert C. Martin', '9780132350884'),
    ('Effective Java',                     'Joshua Bloch',     '9780134685991'),
    ('Spring in Action',                   'Craig Walls',      '9781617297571'),
    ('Designing Data-Intensive Applications', 'Martin Kleppmann', '9781449373320'),
    ('The Pragmatic Programmer',           'David Thomas',     '9780135957059'),
    ('Domain-Driven Design',               'Eric Evans',       '9780321125217'),
    ('Refactoring',                        'Martin Fowler',    '9780134757599'),
    ('Java Concurrency in Practice',       'Brian Goetz',      '9780321349606')
) AS v (title, author, isbn)
WHERE NOT EXISTS (SELECT 1 FROM books b WHERE b.isbn = v.isbn);

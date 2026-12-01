-- lab13 (variant 12): shelves and the books placed on them; ShelfService.layout reads these.
CREATE TABLE shelf (
    id BIGSERIAL PRIMARY KEY,
    code VARCHAR(20) NOT NULL UNIQUE,
    location VARCHAR(100) NOT NULL,
    capacity INTEGER NOT NULL
);

CREATE TABLE shelf_slot (
    id BIGSERIAL PRIMARY KEY,
    shelf_id BIGINT NOT NULL REFERENCES shelf (id),
    slot_no INTEGER NOT NULL,
    book_title VARCHAR(200) NOT NULL,
    quantity INTEGER NOT NULL,
    min_quantity INTEGER NOT NULL,
    CONSTRAINT uq_shelf_slot UNIQUE (shelf_id, slot_no)
);

INSERT INTO shelf (code, location, capacity) VALUES
    ('A1', 'Reading hall, row A', 6),
    ('B2', 'Technology section, row B', 4);

INSERT INTO shelf_slot (shelf_id, slot_no, book_title, quantity, min_quantity)
    SELECT id, 1, 'Effective Java', 5, 2 FROM shelf WHERE code = 'A1';
INSERT INTO shelf_slot (shelf_id, slot_no, book_title, quantity, min_quantity)
    SELECT id, 2, 'Clean Code', 3, 2 FROM shelf WHERE code = 'A1';
INSERT INTO shelf_slot (shelf_id, slot_no, book_title, quantity, min_quantity)
    SELECT id, 3, 'Spring in Action', 1, 2 FROM shelf WHERE code = 'A1';
INSERT INTO shelf_slot (shelf_id, slot_no, book_title, quantity, min_quantity)
    SELECT id, 1, 'Designing Data-Intensive Applications', 4, 1 FROM shelf WHERE code = 'B2';
INSERT INTO shelf_slot (shelf_id, slot_no, book_title, quantity, min_quantity)
    SELECT id, 2, 'Java Concurrency in Practice', 2, 1 FROM shelf WHERE code = 'B2';

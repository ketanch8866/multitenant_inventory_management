-- =====================================================================
-- STOCK_LEVELS — units on hand per product, kept in step with the stock_movements ledger.
--
-- The ledger stays the truth. Availability used to be SUM(IN) - SUM(OUT) over every row of a product, computed under a
-- lock on each write and again for every product on every read. Now each movement moves one row here with a single
-- atomic statement, so a write and a read both touch one row no matter how long the ledger grows, and the CHECK below
-- is what stops stock from going negative, whatever the application does.
--
-- No row means "never had stock" (zero). The application never needs a row to exist before the first IN.
-- =====================================================================
CREATE TABLE stock_levels
(
    product_id VARCHAR(36) NOT NULL,
    on_hand    INTEGER     NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,

    CONSTRAINT pk_stock_levels PRIMARY KEY (product_id),
    CONSTRAINT fk_stock_levels_product FOREIGN KEY (product_id) REFERENCES products (id) ON DELETE RESTRICT,
    CONSTRAINT ck_stock_levels_on_hand_not_negative CHECK (on_hand >= 0)
);

COMMENT ON TABLE stock_levels IS 'Units on hand per product. Derived from stock_movements and updated in the same transaction as each movement.';

-- V1 still describes the old way (SUM under a pessimistic lock); an applied migration cannot be edited, the comment can.
COMMENT ON TABLE stock_movements IS 'Append-only stock ledger per tenant: entries are never updated or deleted, only corrected by a reversal entry. Units on hand per product are kept in stock_levels, updated in the same transaction as each movement.';

-- Starting from a ledger that already adds up to less than zero would mean inventing a number, so stop and say so.
-- The migration runs in one transaction: nothing is created, and the tenant stays at the previous version.
DO
$$
DECLARE
broken INTEGER;
BEGIN
SELECT count(*)
INTO broken
FROM (SELECT product_id
      FROM stock_movements
      WHERE deleted = FALSE
      GROUP BY product_id
      HAVING SUM(CASE WHEN type_mvt = 'IN' THEN quantity ELSE -quantity END) < 0) negative_totals;
IF broken > 0 THEN
        RAISE EXCEPTION 'The stock ledger adds up to less than zero for % product(s). Add a correcting IN movement for each, then migrate again.', broken;
END IF;
END
$$;

INSERT INTO stock_levels (product_id, on_hand, updated_at)
SELECT p.id,
       COALESCE(SUM(CASE WHEN m.type_mvt = 'IN' THEN m.quantity ELSE -m.quantity END), 0),
       now()
FROM products p
         LEFT JOIN stock_movements m ON m.product_id = p.id AND m.deleted = FALSE
GROUP BY p.id;

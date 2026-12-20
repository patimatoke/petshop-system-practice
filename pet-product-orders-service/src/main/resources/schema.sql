CREATE TABLE IF NOT EXISTS pet_product_orders (
    id BIGSERIAL PRIMARY KEY,
    buyer_id BIGINT NOT NULL,
    product TEXT NOT NULL,
    brand TEXT NOT NULL,
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    delivered BOOLEAN NOT NULL DEFAULT FALSE
);

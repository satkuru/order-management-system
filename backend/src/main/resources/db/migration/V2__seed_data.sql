INSERT INTO customers (id, name, email, created_at) VALUES
    ('11111111-1111-1111-1111-111111111111', 'Ada Lovelace',  'ada@example.com',   now()),
    ('22222222-2222-2222-2222-222222222222', 'Alan Turing',   'alan@example.com',  now()),
    ('33333333-3333-3333-3333-333333333333', 'Grace Hopper',  'grace@example.com', now());

INSERT INTO products (id, sku, name, price, stock_quantity, created_at) VALUES
    ('aaaaaaaa-0000-0000-0000-000000000001', 'MOUSE-001',    'Wireless Mouse',       29.99, 100, now()),
    ('aaaaaaaa-0000-0000-0000-000000000002', 'KEYB-001',     'Mechanical Keyboard',  89.50,  50, now()),
    ('aaaaaaaa-0000-0000-0000-000000000003', 'MON-001',      '27" 4K Monitor',      349.00,  20, now()),
    ('aaaaaaaa-0000-0000-0000-000000000004', 'USBC-HUB-001', 'USB-C Hub',            45.00,  75, now()),
    ('aaaaaaaa-0000-0000-0000-000000000005', 'HEADSET-001',  'Noise-Cancelling Headset', 199.99, 30, now());

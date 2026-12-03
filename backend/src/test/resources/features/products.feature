Feature: Product catalogue
  As a stock manager
  I want to maintain products and their stock levels

  Scenario: Create a product
    When I create a product with SKU "LAMP-001", name "Desk Lamp", price 24.50 and stock 12
    Then the response status is 201
    And the response has a Location header
    And the stock of product "LAMP-001" is 12

  Scenario: SKUs are unique
    Given a product with SKU "LAMP-001", name "Desk Lamp", price 24.50 and stock 12 exists
    When I create a product with SKU "LAMP-001", name "Other Lamp", price 9.99 and stock 1
    Then the response status is 409

  Scenario: Invalid product data is rejected with field errors
    When I create a product with SKU "", name "Broken", price -1.00 and stock -3
    Then the response status is 400
    And the response has field errors for "sku, price, stockQuantity"

  Scenario: Update a product's price and stock
    Given a product with SKU "LAMP-001", name "Desk Lamp", price 24.50 and stock 12 exists
    When I update product "LAMP-001" to name "Desk Lamp XL", price 29.00 and stock 20
    Then the response status is 200
    And the stock of product "LAMP-001" is 20

Feature: Order lifecycle
  As a sales clerk
  I want to place orders and move them through their lifecycle
  So that stock and customers are kept up to date

  Background:
    Given a customer named "Ada Lovelace" with email "ada.bdd@example.com" exists
    And the following products exist:
      | sku     | name                | price | stock |
      | MOUSE-B | Wireless Mouse      | 29.99 | 100   |
      | KEYB-B  | Mechanical Keyboard | 89.50 | 50    |
      | MON-B   | 4K Monitor          | 349.00| 2     |

  Scenario: Place an order with multiple items
    When customer "ada.bdd@example.com" places an order for:
      | sku     | quantity |
      | MOUSE-B | 2        |
      | KEYB-B  | 1        |
    Then the response status is 201
    And the order status is "CREATED"
    And the order total is 149.48
    And the order has 2 items
    And the order line for "MOUSE-B" has quantity 2 and line total 59.98
    And the order line for "KEYB-B" has quantity 1 and line total 89.50
    And the stock of product "MOUSE-B" is 98
    And the stock of product "KEYB-B" is 49

  Scenario: Ordering more than the available stock is rejected
    When customer "ada.bdd@example.com" places an order for:
      | sku     | quantity |
      | MOUSE-B | 1        |
      | MON-B   | 3        |
    Then the response status is 409
    And the response is a problem with title "Conflict"
    And the problem detail contains "Insufficient stock"
    And the stock of product "MOUSE-B" is 100
    And the stock of product "MON-B" is 2

  Scenario: An order moves through the full lifecycle
    Given customer "ada.bdd@example.com" has placed an order for 1 "MOUSE-B"
    When I change the order status to "CONFIRMED"
    Then the response status is 200
    And the order status is "CONFIRMED"
    When I change the order status to "SHIPPED"
    Then the response status is 200
    And the order status is "SHIPPED"
    When I change the order status to "DELIVERED"
    Then the response status is 200
    And the order status is "DELIVERED"

  Scenario Outline: Status transition from <from> to <to> returns <code>
    Given customer "ada.bdd@example.com" has placed an order for 1 "MOUSE-B"
    And the order has been moved to status "<from>"
    When I change the order status to "<to>"
    Then the response status is <code>
    And the stored order status is "<expected>"

    Examples: allowed transitions
      | from      | to        | code | expected  |
      | CREATED   | CONFIRMED | 200  | CONFIRMED |
      | CREATED   | CANCELLED | 200  | CANCELLED |
      | CONFIRMED | SHIPPED   | 200  | SHIPPED   |
      | CONFIRMED | CANCELLED | 200  | CANCELLED |
      | SHIPPED   | DELIVERED | 200  | DELIVERED |

    Examples: rejected transitions
      | from      | to        | code | expected  |
      | CREATED   | SHIPPED   | 409  | CREATED   |
      | CREATED   | DELIVERED | 409  | CREATED   |
      | CONFIRMED | CREATED   | 409  | CONFIRMED |
      | SHIPPED   | CANCELLED | 409  | SHIPPED   |
      | DELIVERED | SHIPPED   | 409  | DELIVERED |
      | CANCELLED | CONFIRMED | 409  | CANCELLED |

  Scenario: Invalid transition is reported as a problem
    Given customer "ada.bdd@example.com" has placed an order for 1 "MOUSE-B"
    When I change the order status to "DELIVERED"
    Then the response status is 409
    And the response is a problem with title "Conflict"
    And the problem detail contains "CREATED to DELIVERED"

  Scenario: Cancelling an order restores stock
    Given customer "ada.bdd@example.com" has placed an order for 5 "KEYB-B"
    And the stock of product "KEYB-B" is 45
    When I cancel the order
    Then the response status is 204
    And the stored order status is "CANCELLED"
    And the stock of product "KEYB-B" is 50

  Scenario: A shipped order cannot be cancelled
    Given customer "ada.bdd@example.com" has placed an order for 1 "MOUSE-B"
    And the order has been moved to status "SHIPPED"
    When I cancel the order
    Then the response status is 409
    And the stock of product "MOUSE-B" is 99

  Scenario: Every order change is published to Kafka and recorded in the event history
    Given customer "ada.bdd@example.com" has placed an order for 2 "MOUSE-B"
    When I change the order status to "CONFIRMED"
    And I cancel the order
    Then within 30 seconds the order event history contains:
      | eventType            | status    |
      | ORDER_CREATED        | CREATED   |
      | ORDER_STATUS_CHANGED | CONFIRMED |
      | ORDER_CANCELLED      | CANCELLED |

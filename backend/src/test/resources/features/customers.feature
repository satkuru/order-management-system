Feature: Customer management
  As a sales clerk
  I want to register customers
  So that orders can be placed on their behalf

  Scenario: Register a new customer
    When I register a customer named "Margaret Hamilton" with email "Margaret@Example.com"
    Then the response status is 201
    And the response has a Location header
    And the customer email is "margaret@example.com"
    And the customer list contains "margaret@example.com"

  Scenario: Email addresses are unique (case-insensitive)
    Given a customer named "Margaret Hamilton" with email "margaret@example.com" exists
    When I register a customer named "Another Margaret" with email "MARGARET@example.com"
    Then the response status is 409
    And the response is a problem with title "Conflict"

  Scenario: Invalid customer data is rejected with field errors
    When I register a customer named "" with email "not-an-email"
    Then the response status is 400
    And the response has field errors for "name, email"

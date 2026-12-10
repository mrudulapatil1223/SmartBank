# Test scenarios

The regression suite contains **40 cases** across four layers. Authentication and registration failures assert their displayed API or UI messages. Transfer rejection tests check that balances stay unchanged.

## UI

| Case | Coverage |
| --- | --- |
| SB-UI-001 | Valid login |
| SB-UI-002 | Unregistered email |
| SB-UI-003 | Incorrect password |
| SB-UI-004 | Empty login credentials |
| SB-UI-005 | Sign out invalidates entry to dashboard |
| SB-UI-006 | Anonymous navigation to a protected account |
| SB-UI-007 | Customer registration |
| SB-UI-008 | Duplicate email registration |
| SB-UI-009 | Registration requires a name |
| SB-UI-010 | Invalid customer email format |
| SB-UI-011 | Password below minimum length |
| SB-UI-012 | Create savings account |
| SB-UI-013 | Create current account |
| SB-UI-014 | Account details display correct account number and type |
| SB-UI-015 | New account starts at zero |
| SB-UI-016 | Account details show owner and deny another customer's account |
| SB-UI-017 | Fund transfer updates sender balance |
| SB-UI-018 | Insufficient funds rejected |
| SB-UI-019 | Zero amount rejected |
| SB-UI-020 | Negative amount rejected |
| SB-UI-021 | Unknown destination account rejected |
| SB-UI-022 | Transfer to source account rejected |
| SB-UI-023 | Transfer exactly the available balance |
| SB-UI-024 | Decimal transfer preserves cents |
| SB-UI-025 | Repeated submission does not debit twice |
| SB-UI-026 | Transfer confirmation shows completed status and reference |
| SB-UI-027 | Debit history shows reference, amount, status and updated balance |
| SB-UI-028 | Deposit shows a completed credit and updated balance |

## API

| Case | Coverage |
| --- | --- |
| SB-API-001 | Customer creation and authenticated session |
| SB-API-002 | Account creation and retrieval |
| SB-API-003 | Transfer receipt and transaction history |
| SB-API-004 | Invalid authentication and missing session |
| SB-API-005 | Malformed and incomplete transfer payloads |
| SB-API-006 | Unknown account |
| SB-API-007 | Insufficient funds preserve both balances |
| SB-API-008 | Another customer cannot read or debit an account |

## DB

| Case | Coverage |
| --- | --- |
| SB-DB-001 | Customer and account persistence |
| SB-DB-002 | Ledger, reference uniqueness, and rollback |

## INT

| Case | Coverage |
| --- | --- |
| SB-INT-001 | Real transfer reconciles through UI, API, and JDBC |
| SB-INT-002 | Controlled in-memory discrepancy is detected |

Smoke covers UI sign-in, sign-out, customer registration, and API session lifecycle. Sanity covers basic account creation, transfer and history, database persistence, and both reconciliation cases.

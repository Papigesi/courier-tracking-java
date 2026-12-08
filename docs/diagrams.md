The diagrams have not yet been updated to show Spring Security, JWT/HTTP Basic authentication, or the users table (named `user` in `database/03-users.sql`).

## High-Level Architecture of the System 

![High-Level Architecture](./architecture.svg)

## EER Diagram for Database

![EER Diagram](./eer-diagram.png)

## Sequence Diagram for Courier Tracking
![Sequence Diagram](./courier-sequence-diagram.svg)

## Technical Overview

The application follows a layered monolithic architecture, separating REST endpoints, business logic, and database access. 
The Spring Boot application and MySQL database run in separate containers managed by Docker Compose.

Location processing is performed within a transaction using pessimistic locking to prevent concurrent updates to the same courier. 
Duplicate locations are ignored and out-of-order locations trigger distance correction algorithm. 
Distance calculations are encapsulated using the Strategy Pattern.

Spring application events decouple location processing from store visitation through the Observer Pattern. 
Store entrances are evaluated based on the 100-meter radius and 60-second reentry rule. 
Accepted visits are persisted within the transaction and logged only after a successful commit.

The database maintains both the courier's latest state and historical location records. 
Composite indexes support chronological location lookups and visitation queries. Unique constraints and foreign keys ensure data integrity.

# Wallet and Payment Services

Wallet manages balances and records each successful balance change in its ledger. Payment coordinates transfers using HTTP for debit and Kafka for credit and refunds.

## Decision log

### Wallet Service

#### Build and libraries
Java 21. We use Java 21 to build and run the Wallet Service. The Maven java.version property tells the build to target Java 21.

Spring Boot Maven parent. Spring Boot 4.2.0 manages the versions of the libraries and build plugins we use. This lets us declare most dependencies without choosing each version ourselves.

Maven Wrapper. The wrapper uses Maven 3.10.2 so developers who run the wrapper build with the same Maven version.

Spring Boot Maven plugin. This plugin packages the application as an executable WAR that we can start with java -jar.

Maven Compiler Plugin. We configure the compiler to run Lombok when it compiles our Java code. That makes the generated constructors and getters available when we build outside the IDE.

Spring Boot Web MVC starter. This gives us the tools to receive HTTP requests, read JSON, and return responses from our wallet endpoints. It also brings in Jackson and Tomcat.

Spring Boot Data JPA starter. This gives us repositories, Hibernate, and transaction support. We use it to read and save wallet data and to lock a wallet row before changing its balance.

MySQL Connector/J. This is the driver that lets Hibernate and Flyway connect to MySQL. Our application uses JPA repositories to work with the database.

Spring Boot Flyway starter. This runs our numbered SQL scripts when the application starts. The scripts let us create the same tables, indexes, and constraints in each environment.

Flyway MySQL module. This gives Flyway the support it needs to run migrations against MySQL.

Spring Boot Actuator starter. This provides a health endpoint so we can check whether the application is running. It also provides support for metrics.

Spring Boot DevTools. This can restart the service automatically when we make local code changes, which saves time during development.

Lombok. This generates code such as getters and some constructors. We still write the balance-changing method explicitly so its behavior is easy to review.

Spring Boot Test starter. This provides JUnit, Mockito, and Spring test support. We use them to run tests, check results, and force failures at specific points.

Springdoc and Swagger UI. Springdoc generates documentation from our controllers. Swagger UI lets us view the API and send test requests from a browser.
#### Configuration
spring.application.name. Names the application wallet-service so we can identify it in logs and monitoring.

spring.datasource.url. Tells the application which MySQL server and database to connect to. The integration test profile points to the separate wallet_test database.

spring.datasource.username. Provides the MySQL account name. We can supply it through an environment variable so each environment can use its own account.

spring.datasource.password. Provides the password for the MySQL account. Use environment variables to supply database passwords before sharing the project.

spring.datasource.driver-class-name. Explicitly selects the MySQL driver, com.mysql.cj.jdbc.Driver. Spring Boot can also infer the driver from a jdbc:mysql: URL.

Application time zone. LocalDateTime.now() uses the time zone of the Java process. Set Asia/Kolkata in the local launch settings for IST timestamps.

spring.flyway.enabled. Allows Flyway to apply database migrations during startup.

spring.flyway.locations. Tells Flyway to find our SQL scripts in classpath:db/migration.

spring.flyway.validate-migration-naming. Makes Flyway report incorrectly named migration files when enabled. For example, V1__wallet_schema.sql needs two underscores after V1.

spring.jpa.hibernate.ddl-auto. We use validate so Hibernate checks that the Java entity mappings match the database. Flyway creates and changes the schema.

spring.jpa.open-in-view. We set this to false so the service loads the data it needs before returning a response. This avoids extra database queries while Spring turns the response into JSON.

management.endpoints.web.exposure.include. Controls which Actuator endpoints are available over HTTP, such as health and metrics.
#### Annotations
@SpringBootApplication. Starts Spring Boot’s configuration and lets it find the wallet classes under the application package.

@Override. Lets the compiler check that the servlet initializer is replacing the correct method from its parent class.

@SpringBootTest. Starts the Spring application context for the integration tests so we can use the real services and repositories.

@Test. Tells JUnit which methods to run as tests.

@Entity. Tells Hibernate that the Java class represents database records.

@Table. Specifies the database table that the entity uses.

@Id. Identifies the field that uniquely identifies a database row.

@GeneratedValue(strategy = GenerationType.IDENTITY). Lets MySQL generate the ID when Hibernate inserts a row.

@Column. Connects a Java field to a database column. It can also describe details such as the field length and the number of decimal places.

@Enumerated(EnumType.STRING). Stores enum names such as ACTIVE and SUCCEEDED. The values are readable in MySQL, and changing the order of the enum constants won’t change their meaning.

@Immutable. Tells Hibernate that the stored record is read-only after it is created. MySQL triggers also prevent direct changes to ledger entries.

@Getter. Generates methods for reading fields. The wallet has an explicit method for changing its balance.

@NoArgsConstructor(access = AccessLevel.PROTECTED). Gives Hibernate a constructor it can use when loading an existing row from MySQL.

@RequiredArgsConstructor. Generates a constructor for required fields where we use it. The wallet itself uses an explicit constructor so its initial values are easy to see.

@NonNull. Marks fields Lombok should check for null. Request validation separately checks rules such as whether a string is blank.
#### Schema and financial decisions
Money. Java uses BigDecimal, and MySQL uses DECIMAL(19,4). Both let us work with exact decimal amounts.

Wallet ownership and balance. MySQL allows only one wallet per customer and currency. A new wallet starts as ACTIVE with a balance of zero. A database constraint blocks negative balances.

Enums. WalletStatus describes the wallet’s state. WalletOperationType describes what was requested. WalletOperationResult records whether it succeeded or was rejected. WalletLedgerEntryType only includes debit and credit because wallet creation does not move money.

Shared operation table. wallet_operations saves the result of each request so that a retry can get the same answer. Creation keys start with CREATE:. Debit and credit keys start with MUTATION:. The database keeps each stored operation key unique.

Immutable ledger. Each ledger row records the original operation ID, the amount, and the balance after the change. The operation ID is unique so the same operation cannot create two ledger entries. MySQL triggers reject updates and deletes.

Pessimistic locking and transaction boundary. The service locks the wallet row before checking and changing the balance. A successful balance change, operation result, and ledger entry are saved in one transaction. If a write fails, MySQL rolls back the changes made in that transaction.

JpaRepository for wallet accounts and operation outcomes
WalletRepository and WalletOperationRepository use JpaRepository to get standard methods like save() and findById(). The wallet repository also has a separate method that locks a wallet row for debit or credit.

Repository for ledger entries
WalletLedgerRepository uses the smaller Spring Data Repository interface so we can expose only the methods the ledger needs. The service uses save() to add a new row. The database triggers enforce the rule against editing or deleting existing rows.

Derived repository queries
Spring Data builds queries from names such as findByOperationId() and existsByCustomerIdAndCurrency(). The database has indexes on those fields so it can find the relevant rows efficiently.

@Lock(LockModeType.PESSIMISTIC_WRITE)
This requests a lock on the wallet row. While one debit holds the lock, another debit on the same wallet waits. The lock is released when the transaction commits or rolls back.

@Query
This defines the query used by findByIdForUpdate(). It tells JPA to select the wallet by its primary key.

@Param
@Param("id") tells Spring to use the method’s ID argument as the value of :id in the query.

@RestControllerAdvice
WalletExceptionHandler uses this annotation to handle errors from the wallet controllers in one place. This gives callers a consistent JSON error response.

@ExceptionHandler
Each method handles a type of error, such as an invalid request, unreadable JSON, or insufficient funds. It chooses how the API should respond.

WalletException
Carries a wallet error code and a message that can be shown to the caller. The exception handler uses the code to choose the HTTP status.

WalletErrorCode
Gives clients a clear reason for an error. For example, insufficient funds and an idempotency conflict can both return HTTP 409. The code identifies which problem occurred.
Error code to HTTP status mapping
The handler uses a Java switch to choose the response status. Invalid input returns 400, a missing wallet or operation returns 404, and conflicts return 409. If we add a new enum value, we must decide how the API should handle it.

WalletErrorResponse
Returns an error code, a message, a correlation ID, and any field errors. The correlation ID helps us find the same request in the logs. The response includes it in both the body and the X-Correlation-Id header.
Business rejections and transaction rollback
For a business rejection such as insufficient funds, the service saves the outcome before returning the error. This lets a retry get the same answer. A technical failure during a write causes the transaction to roll back.

@Service
Tells Spring to create the command and query services. The command service handles changes. The query service reads wallets and operation results.

@RestController
Marks WalletController as the class that receives HTTP requests and returns JSON responses.

@RequestMapping
Sets /wallets as the shared starting path for the wallet routes.

@PostMapping
Connects a POST request to a method. For example, POST /wallets creates a wallet and returns 201 Created with its URL in the Location header.

@GetMapping
Connects a GET request to a method. For example, GET /wallets/{id} returns the wallet’s current balance.

@RequestHeader
Reads the Idempotency-Key header for wallet creation. The service saves the key with the original request fingerprint and response.

@NotBlank and @Size on the creation key
@NotBlank rejects an empty or whitespace-only key. @Size(max = 120) limits its length. These checks happen before the service starts a transaction.

@RequestBody
Reads the JSON body and converts it into the Java request object.

@Valid
Checks the rules defined on the request object. If a field fails validation, the request returns an error before the wallet is changed.

@PathVariable
Reads the wallet ID from the URL and passes it to the controller method.

@Positive
Rejects a wallet ID of zero or less. If a positive ID does not exist, the service returns 404.

READ_COMMITTED
Lets a transaction see changes that other transactions have already committed. During debit and credit, the wallet row lock makes requests check the balance one at a time.

**`@Transactional`** groups the balance change, operation outcome, and ledger entry in one write transaction. A runtime error during the write rolls back those changes.

**`Propagation.NEVER`** requires Wallet REST command methods to run outside a transaction. The separate WalletTransactions bean owns the write transaction, so the command service can handle a duplicate-key failure after rollback.

@Transactional(readOnly = true)
Sets a read transaction for wallet and operation lookups. The query service reads the data and prepares the response within that transaction.

Debit and credit API
POST /wallets/{id}/debit takes money out. POST /wallets/{id}/credit adds money. The URL ID identifies the wallet. The operation ID identifies the specific request so it can be retried safely.

Pessimistic wallet locking
The command service locks the wallet row before reading the balance for a debit or credit. For example, if one ₹700 debit leaves ₹300, the next debit checks that ₹300 balance when it gets the lock.


BigDecimal and the balance limit
We keep amounts at four decimal places. The service rejects invalid amounts, checks that a debit has enough funds, and checks that a credit will fit in the database balance column.

Mutation idempotency
The Wallet Service adds MUTATION: to the operation ID for its internal lookup. For new Payment operations, Wallet saves the original payment hash and checks the wallet ID, action, currency, and amount. Direct Wallet calls and older records use the local operation hash. An identical retry returns the saved result. A changed request with the same ID returns 409 IDEMPOTENCY_CONFLICT. The response and ledger keep the original ID.

Durable business rejections
If a debit is rejected for insufficient funds, the service saves the rejection. The wallet balance and ledger stay the same. A retry can then receive the same rejection.

Immutable ledger
Every successful debit or credit adds one ledger entry. It records the amount and the balance after the operation. MySQL prevents the entry from being edited or deleted.

Wallet operation outcome lookup
Idempotency lookup key
The query service receives the original operation ID, such as PAY-9001-DEBIT. It adds MUTATION: to find the stored result and returns the original ID in the response. Payment Service uses that ID to match the result to its transfer step.

Read-only transaction
The lookup reads the saved result without changing the wallet or taking a write lock. A saved rejection includes its reason. If no result is found, the transfer outcome is still unknown. Payment Service needs a definite result before deciding whether to refund.


#### Wallet Service testing
@SpringBootTest
Loads the real wallet services, repositories, and transaction settings. This lets the integration tests exercise the way the Wallet Service actually saves and rolls back data.

@ActiveProfiles("test") and @TestPropertySource
Load application-test.properties for the integration tests. This points them at wallet_test, which is separate from the normal wallet database.

@MockitoSpyBean
Lets a test force a real repository to fail at a chosen step. One test forces the creation outcome save to fail. Another forces the receiver’s ledger save to fail. The other database writes still use MySQL.

@PersistenceContext
Gives the rollback test access to the JPA entity manager. The test calls flush() to send the balance update to MySQL before forcing the error. This proves there was a write to roll back.

JdbcTemplate in tests
Reads balances, operation records, and ledger rows directly from MySQL. It also sends direct update and delete statements to verify that the ledger triggers block them.

Rollback assertions
The wallet creation test checks that the wallet row disappears when saving its outcome fails. The receiver-credit test checks that the receiver stays at zero after rollback, while the sender’s earlier debit stays committed. The tests check MySQL after the service transaction finishes.

Concurrent debits
The test sends two ₹700 debit requests at the same time to a wallet with ₹1,000. The expected result is one success, one insufficient-funds rejection, a final balance of ₹300, and one debit ledger entry.

### Payment Service and Kafka

#### Build and libraries
Spring Boot Kafka starter. Gives both services the tools to send and receive Kafka messages.

Spring Boot REST Client starter. Gives Payment Service the RestClient it uses to call Wallet over HTTP.

Resilience4j. Provides the circuit breaker for Payment calls to Wallet. Payment pauses calls after repeated failures and then allows trial calls to check if Wallet has recovered.

Spring Boot AspectJ starter. Lets Spring run audit code around methods marked with @AuditLog.

Micrometer. Provides the gauges for pending outbox messages, the age of the oldest pending message, and pending refunds. Actuator exposes these values over HTTP.

Awaitility. Lets the Kafka integration test wait for background processing before it checks the result.

#### Configuration
spring.kafka.bootstrap-servers. Points Payment and Wallet to the Kafka broker.

spring.kafka.consumer.group-id. Gives each service its own consumer group so Kafka can track its progress.

spring.kafka.consumer.enable-auto-commit and spring.kafka.listener.ack-mode. We turn off Kafka auto-commit and use record acknowledgment so Spring can acknowledge a result after processing it.

spring.kafka.producer.acks and enable.idempotence. The producer waits for broker acknowledgment and can retry sends with Kafka producer idempotence. Our own outbox and inbox also handle repeated messages.

payment.wallet.base-url and spring.http.clients timeouts. Set the Wallet address and limit how long Payment waits for a REST connection or reply.

payment.saga.enabled and payment.kafka.enabled. Turn on the debit and recovery jobs and the Kafka processing in Payment.

#### Annotations
@EnableScheduling and @Scheduled. Enable background jobs and set how often they check for debits, pending messages, or missing results.

@ConditionalOnProperty. Starts a worker or Kafka listener only when its setting is enabled.

@KafkaListener. Connects a method to the Kafka topic it reads.

@CircuitBreaker. Protects Payment REST calls to Wallet.

@AuditLog, @Aspect, and @Around. Mark the methods we audit and record how those calls finish.

@AssertTrue and @JsonIgnore. Check that the source and destination wallets are different and keep the validation helper out of the JSON body.

#### Data and transaction choices
Payment request hash. Payment creates one hash from the original transfer and sends it with debit, credit, and refund. Each step has its own operation ID. Wallet checks the saved operation details when it receives a retry.

Outbox and inbox. The outbox saves a message before it is sent. The inbox tracks messages already handled. These records help the services recover and handle repeated messages.

Payment row locks and worker claims. Payment uses short database transactions to claim and update its work. The network call happens after the claim transaction ends.

Compensation and recovery. Payment queues a refund when Wallet confirms that the destination credit failed. If a result is missing, Payment uses the saved operation ID to check what Wallet did.

Dead-letter topics. Requests and results that cannot be handled go to separate Kafka topics. A dead-letter message does not start a refund.

#### Payment Service testing

**`@TestConfiguration` and `@Import`** define and load test-only Kafka topics for `PaymentKafkaIntegrationTest`.

## Database verification

The [MySQL query plans(query-plans.md) show the actual indexes selected for six Wallet and Payment queries. They also include the N+1 source review.

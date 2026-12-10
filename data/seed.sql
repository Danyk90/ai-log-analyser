-- AI Log Insight: demo seed data (fictional)
-- 50 error events in 8 groups across 3 services; 4 groups already analysed.
-- Run schema.sql first.

-- Error groups
INSERT INTO error_group (fingerprint, app_name, exception_class, first_seen, last_seen, occurrences, status) VALUES ('5a2e32d4f9b46581', 'payment-service', 'java.lang.IllegalStateException', TIMESTAMP '2026-12-01 07:09:11', TIMESTAMP '2026-12-08 05:32:59', 7, 'NEW');
INSERT INTO error_group (fingerprint, app_name, exception_class, first_seen, last_seen, occurrences, status) VALUES ('2ddd0d490ceff7d9', 'order-service', 'java.sql.SQLSyntaxErrorException', TIMESTAMP '2026-12-01 12:11:52', TIMESTAMP '2026-12-09 15:29:29', 4, 'ANALYZED');
INSERT INTO error_group (fingerprint, app_name, exception_class, first_seen, last_seen, occurrences, status) VALUES ('bcf1d57524fd83ff', 'inventory-service', 'java.lang.ArrayIndexOutOfBoundsException', TIMESTAMP '2026-12-01 16:50:01', TIMESTAMP '2026-12-08 11:29:41', 7, 'ANALYZED');
INSERT INTO error_group (fingerprint, app_name, exception_class, first_seen, last_seen, occurrences, status) VALUES ('66378be23be379a9', 'order-service', 'org.springframework.web.client.HttpClientErrorException$Unauthorized', TIMESTAMP '2026-12-01 18:11:46', TIMESTAMP '2026-12-09 11:21:57', 4, 'NEW');
INSERT INTO error_group (fingerprint, app_name, exception_class, first_seen, last_seen, occurrences, status) VALUES ('599d93ec43dcfca9', 'payment-service', 'java.net.SocketTimeoutException', TIMESTAMP '2026-12-01 18:57:04', TIMESTAMP '2026-12-09 07:12:30', 7, 'ANALYZED');
INSERT INTO error_group (fingerprint, app_name, exception_class, first_seen, last_seen, occurrences, status) VALUES ('9ea0ab3173c9f291', 'inventory-service', 'org.springframework.orm.ObjectOptimisticLockingFailureException', TIMESTAMP '2026-12-01 22:39:47', TIMESTAMP '2026-12-03 13:41:24', 2, 'NEW');
INSERT INTO error_group (fingerprint, app_name, exception_class, first_seen, last_seen, occurrences, status) VALUES ('f729a0fb33686b1d', 'inventory-service', 'org.springframework.dao.DataIntegrityViolationException', TIMESTAMP '2026-12-03 20:04:35', TIMESTAMP '2026-12-08 11:49:53', 6, 'NEW');
INSERT INTO error_group (fingerprint, app_name, exception_class, first_seen, last_seen, occurrences, status) VALUES ('8ae08cc2ae60f43f', 'order-service', 'java.lang.NullPointerException', TIMESTAMP '2026-12-04 12:51:12', TIMESTAMP '2026-12-09 07:15:09', 13, 'ANALYZED');

-- Error events
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('payment-service', 'PaymentService', TIMESTAMP '2026-12-01 07:09:11', 'ERROR', '8498e113-b227-462c-f53d-4330cdda24ba', 'pzielinski', 'Capture rejected for payment PAY-42662', 'java.lang.IllegalStateException', 'java.lang.IllegalStateException: Payment already captured; cannot capture twice
	at com.shop.payment.model.Payment.capture(Payment.java:73)
	at com.shop.payment.service.PaymentService.capture(PaymentService.java:91)
	at com.shop.payment.listener.OrderShippedListener.onEvent(OrderShippedListener.java:29)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '5a2e32d4f9b46581');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('order-service', 'OrderRepository', TIMESTAMP '2026-12-01 12:11:52', 'ERROR', 'b38a088c-a65e-d389-b74d-0fb132e70629', 'kwojcik', 'Order search failed for customer CUST-325', 'java.sql.SQLSyntaxErrorException', 'java.sql.SQLSyntaxErrorException: Unknown column ''o.delivery_region'' in ''where clause''
	at com.mysql.cj.jdbc.exceptions.SQLError.createSQLException(SQLError.java:121)
	at com.shop.order.repository.OrderSearchRepository.findByRegion(OrderSearchRepository.java:64)
	at com.shop.order.service.OrderQueryService.search(OrderQueryService.java:33)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '2ddd0d490ceff7d9');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('inventory-service', 'StockAllocator', TIMESTAMP '2026-12-01 16:50:01', 'ERROR', 'c1156d6d-0a4e-5b70-a6d9-64a3f510ab53', 'jkowalski', 'Stock allocation failed for order ORD-42411', 'java.lang.ArrayIndexOutOfBoundsException', 'java.lang.ArrayIndexOutOfBoundsException: Index 3 out of bounds for length 3
	at com.shop.inventory.service.StockAllocator.allocate(StockAllocator.java:112)
	at com.shop.inventory.service.InventoryService.reserve(InventoryService.java:66)
	at com.shop.inventory.listener.OrderCreatedListener.onEvent(OrderCreatedListener.java:24)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', 'bcf1d57524fd83ff');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('order-service', 'ShippingClient', TIMESTAMP '2026-12-01 18:11:46', 'ERROR', '6c4a37ea-4906-17f2-747b-6dbac8fe3ccd', 'system', 'Shipping label request rejected for order ORD-82845', 'org.springframework.web.client.HttpClientErrorException$Unauthorized', 'org.springframework.web.client.HttpClientErrorException$Unauthorized: 401 Unauthorized: "{\"error\":\"invalid_token\"}"
	at org.springframework.web.client.DefaultResponseErrorHandler.handleError(DefaultResponseErrorHandler.java:106)
	at com.shop.order.client.ShippingClient.createLabel(ShippingClient.java:48)
	at com.shop.order.service.FulfilmentService.ship(FulfilmentService.java:71)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '66378be23be379a9');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('payment-service', 'PaymentService', TIMESTAMP '2026-12-01 18:14:44', 'ERROR', '7c441fe7-ab42-20a7-474a-493b3ceddf2d', 'anowak', 'Capture rejected for payment PAY-84847', 'java.lang.IllegalStateException', 'java.lang.IllegalStateException: Payment already captured; cannot capture twice
	at com.shop.payment.model.Payment.capture(Payment.java:73)
	at com.shop.payment.service.PaymentService.capture(PaymentService.java:91)
	at com.shop.payment.listener.OrderShippedListener.onEvent(OrderShippedListener.java:29)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '5a2e32d4f9b46581');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('payment-service', 'PaymentGatewayClient', TIMESTAMP '2026-12-01 18:57:04', 'ERROR', '6160a6b4-9360-715f-c3fe-0183e172b725', 'pzielinski', 'Payment authorisation timed out for order ORD-10772', 'java.net.SocketTimeoutException', 'java.net.SocketTimeoutException: Read timed out
	at java.base/sun.nio.ch.NioSocketImpl.timedRead(NioSocketImpl.java:288)
	at com.shop.payment.client.PaymentGatewayClient.authorise(PaymentGatewayClient.java:95)
	at com.shop.payment.service.PaymentService.authorise(PaymentService.java:58)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '599d93ec43dcfca9');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('inventory-service', 'StockService', TIMESTAMP '2026-12-01 22:39:47', 'ERROR', '1eb0e38a-675d-d5af-3c36-5296dca02eec', 'kwojcik', 'Concurrent stock update failed for SKU SKU-1651', 'org.springframework.orm.ObjectOptimisticLockingFailureException', 'org.springframework.orm.ObjectOptimisticLockingFailureException: Row was updated or deleted by another transaction (or unsaved-value mapping was incorrect) : [com.shop.inventory.model.StockItem#791]
	at org.hibernate.engine.jdbc.batch.internal.BatchingBatch.checkRowCounts(BatchingBatch.java:144)
	at com.shop.inventory.service.StockService.decrement(StockService.java:49)
	at com.shop.inventory.service.InventoryService.reserve(InventoryService.java:71)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '9ea0ab3173c9f291');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('inventory-service', 'StockAllocator', TIMESTAMP '2026-12-02 12:38:58', 'ERROR', '935f2b0a-a138-4ddc-e2d9-de5d6a18ce4c', 'anowak', 'Stock allocation failed for order ORD-60328', 'java.lang.ArrayIndexOutOfBoundsException', 'java.lang.ArrayIndexOutOfBoundsException: Index 3 out of bounds for length 3
	at com.shop.inventory.service.StockAllocator.allocate(StockAllocator.java:112)
	at com.shop.inventory.service.InventoryService.reserve(InventoryService.java:66)
	at com.shop.inventory.listener.OrderCreatedListener.onEvent(OrderCreatedListener.java:24)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', 'bcf1d57524fd83ff');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('payment-service', 'PaymentService', TIMESTAMP '2026-12-02 21:59:45', 'ERROR', 'daf61a26-146d-3f31-fc37-7a4c4a15544d', 'anowak', 'Capture rejected for payment PAY-46434', 'java.lang.IllegalStateException', 'java.lang.IllegalStateException: Payment already captured; cannot capture twice
	at com.shop.payment.model.Payment.capture(Payment.java:73)
	at com.shop.payment.service.PaymentService.capture(PaymentService.java:91)
	at com.shop.payment.listener.OrderShippedListener.onEvent(OrderShippedListener.java:29)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '5a2e32d4f9b46581');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('inventory-service', 'StockService', TIMESTAMP '2026-12-03 13:41:24', 'ERROR', 'ea1fca65-e27a-984d-6548-21d07fcd9eb1', 'system', 'Concurrent stock update failed for SKU SKU-3287', 'org.springframework.orm.ObjectOptimisticLockingFailureException', 'org.springframework.orm.ObjectOptimisticLockingFailureException: Row was updated or deleted by another transaction (or unsaved-value mapping was incorrect) : [com.shop.inventory.model.StockItem#771]
	at org.hibernate.engine.jdbc.batch.internal.BatchingBatch.checkRowCounts(BatchingBatch.java:144)
	at com.shop.inventory.service.StockService.decrement(StockService.java:49)
	at com.shop.inventory.service.InventoryService.reserve(InventoryService.java:71)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '9ea0ab3173c9f291');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('inventory-service', 'ProductImportJob', TIMESTAMP '2026-12-03 20:04:35', 'ERROR', '8a14be62-295b-4715-c333-e8615fb8d16c', 'batch-job', 'Product import failed for SKU SKU-6310', 'org.springframework.dao.DataIntegrityViolationException', 'org.springframework.dao.DataIntegrityViolationException: could not execute statement; SQL [n/a]; constraint [uk_product_sku]
	at org.springframework.orm.jpa.vendor.HibernateJpaDialect.convertHibernateAccessException(HibernateJpaDialect.java:276)
	at com.shop.inventory.batch.ProductImportJob.importRow(ProductImportJob.java:58)
	at com.shop.inventory.batch.ProductImportJob.run(ProductImportJob.java:37)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', 'f729a0fb33686b1d');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('payment-service', 'PaymentService', TIMESTAMP '2026-12-03 23:14:41', 'ERROR', 'b572f3d0-0b5c-ea6a-4135-7e8c30a900ad', 'pzielinski', 'Capture rejected for payment PAY-80575', 'java.lang.IllegalStateException', 'java.lang.IllegalStateException: Payment already captured; cannot capture twice
	at com.shop.payment.model.Payment.capture(Payment.java:73)
	at com.shop.payment.service.PaymentService.capture(PaymentService.java:91)
	at com.shop.payment.listener.OrderShippedListener.onEvent(OrderShippedListener.java:29)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '5a2e32d4f9b46581');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('order-service', 'OrderRepository', TIMESTAMP '2026-12-04 00:29:58', 'ERROR', 'b4d7e28e-271e-3ee2-b1a6-b1f1620e99d3', 'anowak', 'Order search failed for customer CUST-524', 'java.sql.SQLSyntaxErrorException', 'java.sql.SQLSyntaxErrorException: Unknown column ''o.delivery_region'' in ''where clause''
	at com.mysql.cj.jdbc.exceptions.SQLError.createSQLException(SQLError.java:121)
	at com.shop.order.repository.OrderSearchRepository.findByRegion(OrderSearchRepository.java:64)
	at com.shop.order.service.OrderQueryService.search(OrderQueryService.java:33)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '2ddd0d490ceff7d9');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('order-service', 'ShippingClient', TIMESTAMP '2026-12-04 04:34:29', 'ERROR', '2ef91276-6c00-6f61-23e2-fcb472d8567d', 'mwisniewska', 'Shipping label request rejected for order ORD-70637', 'org.springframework.web.client.HttpClientErrorException$Unauthorized', 'org.springframework.web.client.HttpClientErrorException$Unauthorized: 401 Unauthorized: "{\"error\":\"invalid_token\"}"
	at org.springframework.web.client.DefaultResponseErrorHandler.handleError(DefaultResponseErrorHandler.java:106)
	at com.shop.order.client.ShippingClient.createLabel(ShippingClient.java:48)
	at com.shop.order.service.FulfilmentService.ship(FulfilmentService.java:71)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '66378be23be379a9');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('order-service', 'OrderController', TIMESTAMP '2026-12-04 12:51:12', 'ERROR', 'c083b73a-473b-d358-610e-6a64e1301617', 'batch-job', 'Failed to calculate order total for order ORD-65255', 'java.lang.NullPointerException', 'java.lang.NullPointerException: Cannot invoke "java.math.BigDecimal.multiply(java.math.BigDecimal)" because the return value of "com.shop.order.model.OrderLine.getUnitPrice()" is null
	at com.shop.order.service.OrderService.calculateTotal(OrderService.java:87)
	at com.shop.order.service.OrderService.checkout(OrderService.java:52)
	at com.shop.order.web.OrderController.checkout(OrderController.java:41)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '8ae08cc2ae60f43f');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('order-service', 'OrderController', TIMESTAMP '2026-12-04 21:27:10', 'ERROR', '4dcabfb7-001a-9a8b-d56f-03508c459ce2', 'mwisniewska', 'Failed to calculate order total for order ORD-37549', 'java.lang.NullPointerException', 'java.lang.NullPointerException: Cannot invoke "java.math.BigDecimal.multiply(java.math.BigDecimal)" because the return value of "com.shop.order.model.OrderLine.getUnitPrice()" is null
	at com.shop.order.service.OrderService.calculateTotal(OrderService.java:87)
	at com.shop.order.service.OrderService.checkout(OrderService.java:52)
	at com.shop.order.web.OrderController.checkout(OrderController.java:41)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '8ae08cc2ae60f43f');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('payment-service', 'PaymentGatewayClient', TIMESTAMP '2026-12-05 00:10:22', 'ERROR', 'f7294951-8591-31d2-bbda-02422d174fc9', 'system', 'Payment authorisation timed out for order ORD-45400', 'java.net.SocketTimeoutException', 'java.net.SocketTimeoutException: Read timed out
	at java.base/sun.nio.ch.NioSocketImpl.timedRead(NioSocketImpl.java:288)
	at com.shop.payment.client.PaymentGatewayClient.authorise(PaymentGatewayClient.java:95)
	at com.shop.payment.service.PaymentService.authorise(PaymentService.java:58)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '599d93ec43dcfca9');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('payment-service', 'PaymentService', TIMESTAMP '2026-12-05 01:07:29', 'ERROR', '969b6662-0562-8059-568c-c69b1064005c', 'kwojcik', 'Capture rejected for payment PAY-38864', 'java.lang.IllegalStateException', 'java.lang.IllegalStateException: Payment already captured; cannot capture twice
	at com.shop.payment.model.Payment.capture(Payment.java:73)
	at com.shop.payment.service.PaymentService.capture(PaymentService.java:91)
	at com.shop.payment.listener.OrderShippedListener.onEvent(OrderShippedListener.java:29)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '5a2e32d4f9b46581');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('inventory-service', 'StockAllocator', TIMESTAMP '2026-12-05 05:44:35', 'ERROR', '5408f9ac-6601-ddd0-3170-f437a8f7ef5a', 'mwisniewska', 'Stock allocation failed for order ORD-19099', 'java.lang.ArrayIndexOutOfBoundsException', 'java.lang.ArrayIndexOutOfBoundsException: Index 3 out of bounds for length 3
	at com.shop.inventory.service.StockAllocator.allocate(StockAllocator.java:112)
	at com.shop.inventory.service.InventoryService.reserve(InventoryService.java:66)
	at com.shop.inventory.listener.OrderCreatedListener.onEvent(OrderCreatedListener.java:24)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', 'bcf1d57524fd83ff');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('order-service', 'OrderController', TIMESTAMP '2026-12-05 06:38:44', 'ERROR', 'd0a44432-9cd6-c852-714c-7df4e4347d51', 'system', 'Failed to calculate order total for order ORD-76162', 'java.lang.NullPointerException', 'java.lang.NullPointerException: Cannot invoke "java.math.BigDecimal.multiply(java.math.BigDecimal)" because the return value of "com.shop.order.model.OrderLine.getUnitPrice()" is null
	at com.shop.order.service.OrderService.calculateTotal(OrderService.java:87)
	at com.shop.order.service.OrderService.checkout(OrderService.java:52)
	at com.shop.order.web.OrderController.checkout(OrderController.java:41)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '8ae08cc2ae60f43f');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('order-service', 'OrderController', TIMESTAMP '2026-12-05 07:13:01', 'ERROR', '06f028ff-a9ba-5a27-907b-fe36978648f8', 'jkowalski', 'Failed to calculate order total for order ORD-94246', 'java.lang.NullPointerException', 'java.lang.NullPointerException: Cannot invoke "java.math.BigDecimal.multiply(java.math.BigDecimal)" because the return value of "com.shop.order.model.OrderLine.getUnitPrice()" is null
	at com.shop.order.service.OrderService.calculateTotal(OrderService.java:87)
	at com.shop.order.service.OrderService.checkout(OrderService.java:52)
	at com.shop.order.web.OrderController.checkout(OrderController.java:41)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '8ae08cc2ae60f43f');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('inventory-service', 'StockAllocator', TIMESTAMP '2026-12-05 08:43:56', 'ERROR', 'a07295e9-7c0e-8cd8-8573-e793c715b2b9', 'anowak', 'Stock allocation failed for order ORD-45992', 'java.lang.ArrayIndexOutOfBoundsException', 'java.lang.ArrayIndexOutOfBoundsException: Index 3 out of bounds for length 3
	at com.shop.inventory.service.StockAllocator.allocate(StockAllocator.java:112)
	at com.shop.inventory.service.InventoryService.reserve(InventoryService.java:66)
	at com.shop.inventory.listener.OrderCreatedListener.onEvent(OrderCreatedListener.java:24)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', 'bcf1d57524fd83ff');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('inventory-service', 'StockAllocator', TIMESTAMP '2026-12-05 22:06:26', 'ERROR', '2369b584-ff5e-9ff0-ff50-bde4382567b8', 'kwojcik', 'Stock allocation failed for order ORD-74686', 'java.lang.ArrayIndexOutOfBoundsException', 'java.lang.ArrayIndexOutOfBoundsException: Index 3 out of bounds for length 3
	at com.shop.inventory.service.StockAllocator.allocate(StockAllocator.java:112)
	at com.shop.inventory.service.InventoryService.reserve(InventoryService.java:66)
	at com.shop.inventory.listener.OrderCreatedListener.onEvent(OrderCreatedListener.java:24)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', 'bcf1d57524fd83ff');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('inventory-service', 'ProductImportJob', TIMESTAMP '2026-12-06 00:28:03', 'ERROR', '3c835dc0-d944-1fa5-c0e9-ab30ed2662e9', 'anowak', 'Product import failed for SKU SKU-4502', 'org.springframework.dao.DataIntegrityViolationException', 'org.springframework.dao.DataIntegrityViolationException: could not execute statement; SQL [n/a]; constraint [uk_product_sku]
	at org.springframework.orm.jpa.vendor.HibernateJpaDialect.convertHibernateAccessException(HibernateJpaDialect.java:276)
	at com.shop.inventory.batch.ProductImportJob.importRow(ProductImportJob.java:58)
	at com.shop.inventory.batch.ProductImportJob.run(ProductImportJob.java:37)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', 'f729a0fb33686b1d');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('order-service', 'OrderController', TIMESTAMP '2026-12-06 17:55:52', 'ERROR', '430f801d-fad4-09e2-a319-dcb4217d65a0', 'anowak', 'Failed to calculate order total for order ORD-67912', 'java.lang.NullPointerException', 'java.lang.NullPointerException: Cannot invoke "java.math.BigDecimal.multiply(java.math.BigDecimal)" because the return value of "com.shop.order.model.OrderLine.getUnitPrice()" is null
	at com.shop.order.service.OrderService.calculateTotal(OrderService.java:87)
	at com.shop.order.service.OrderService.checkout(OrderService.java:52)
	at com.shop.order.web.OrderController.checkout(OrderController.java:41)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '8ae08cc2ae60f43f');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('order-service', 'OrderController', TIMESTAMP '2026-12-06 19:00:02', 'ERROR', 'ad3c2d6d-1a3d-1fa7-bc89-60a923b8c1e9', 'system', 'Failed to calculate order total for order ORD-81482', 'java.lang.NullPointerException', 'java.lang.NullPointerException: Cannot invoke "java.math.BigDecimal.multiply(java.math.BigDecimal)" because the return value of "com.shop.order.model.OrderLine.getUnitPrice()" is null
	at com.shop.order.service.OrderService.calculateTotal(OrderService.java:87)
	at com.shop.order.service.OrderService.checkout(OrderService.java:52)
	at com.shop.order.web.OrderController.checkout(OrderController.java:41)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '8ae08cc2ae60f43f');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('order-service', 'OrderController', TIMESTAMP '2026-12-06 22:44:01', 'ERROR', '3d1a85dd-506e-5a9a-b758-588dab73295b', 'mwisniewska', 'Failed to calculate order total for order ORD-61876', 'java.lang.NullPointerException', 'java.lang.NullPointerException: Cannot invoke "java.math.BigDecimal.multiply(java.math.BigDecimal)" because the return value of "com.shop.order.model.OrderLine.getUnitPrice()" is null
	at com.shop.order.service.OrderService.calculateTotal(OrderService.java:87)
	at com.shop.order.service.OrderService.checkout(OrderService.java:52)
	at com.shop.order.web.OrderController.checkout(OrderController.java:41)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '8ae08cc2ae60f43f');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('order-service', 'OrderController', TIMESTAMP '2026-12-06 23:13:41', 'ERROR', '36386821-f6e0-7cc0-6c52-c49f9b49bd26', 'kwojcik', 'Failed to calculate order total for order ORD-36365', 'java.lang.NullPointerException', 'java.lang.NullPointerException: Cannot invoke "java.math.BigDecimal.multiply(java.math.BigDecimal)" because the return value of "com.shop.order.model.OrderLine.getUnitPrice()" is null
	at com.shop.order.service.OrderService.calculateTotal(OrderService.java:87)
	at com.shop.order.service.OrderService.checkout(OrderService.java:52)
	at com.shop.order.web.OrderController.checkout(OrderController.java:41)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '8ae08cc2ae60f43f');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('payment-service', 'PaymentService', TIMESTAMP '2026-12-07 00:43:19', 'ERROR', 'ee0caeb5-ecfe-db99-2790-cebdbfddc3d9', 'anowak', 'Capture rejected for payment PAY-33206', 'java.lang.IllegalStateException', 'java.lang.IllegalStateException: Payment already captured; cannot capture twice
	at com.shop.payment.model.Payment.capture(Payment.java:73)
	at com.shop.payment.service.PaymentService.capture(PaymentService.java:91)
	at com.shop.payment.listener.OrderShippedListener.onEvent(OrderShippedListener.java:29)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '5a2e32d4f9b46581');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('order-service', 'OrderController', TIMESTAMP '2026-12-07 01:14:50', 'ERROR', '9b749245-9b1b-c895-2af4-3ab75e6fea07', 'system', 'Failed to calculate order total for order ORD-25012', 'java.lang.NullPointerException', 'java.lang.NullPointerException: Cannot invoke "java.math.BigDecimal.multiply(java.math.BigDecimal)" because the return value of "com.shop.order.model.OrderLine.getUnitPrice()" is null
	at com.shop.order.service.OrderService.calculateTotal(OrderService.java:87)
	at com.shop.order.service.OrderService.checkout(OrderService.java:52)
	at com.shop.order.web.OrderController.checkout(OrderController.java:41)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '8ae08cc2ae60f43f');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('payment-service', 'PaymentGatewayClient', TIMESTAMP '2026-12-07 02:31:49', 'ERROR', '9e87e04c-a208-6977-a9f2-533683f4a9a9', 'mwisniewska', 'Payment authorisation timed out for order ORD-22240', 'java.net.SocketTimeoutException', 'java.net.SocketTimeoutException: Read timed out
	at java.base/sun.nio.ch.NioSocketImpl.timedRead(NioSocketImpl.java:288)
	at com.shop.payment.client.PaymentGatewayClient.authorise(PaymentGatewayClient.java:95)
	at com.shop.payment.service.PaymentService.authorise(PaymentService.java:58)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '599d93ec43dcfca9');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('payment-service', 'PaymentGatewayClient', TIMESTAMP '2026-12-07 03:20:23', 'ERROR', '94a1875d-2db6-9edb-42de-ffccf86c2ca2', 'mwisniewska', 'Payment authorisation timed out for order ORD-15014', 'java.net.SocketTimeoutException', 'java.net.SocketTimeoutException: Read timed out
	at java.base/sun.nio.ch.NioSocketImpl.timedRead(NioSocketImpl.java:288)
	at com.shop.payment.client.PaymentGatewayClient.authorise(PaymentGatewayClient.java:95)
	at com.shop.payment.service.PaymentService.authorise(PaymentService.java:58)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '599d93ec43dcfca9');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('inventory-service', 'ProductImportJob', TIMESTAMP '2026-12-07 13:39:30', 'ERROR', 'af42e12f-3838-b326-8e94-4239b02b61c4', 'mwisniewska', 'Product import failed for SKU SKU-6168', 'org.springframework.dao.DataIntegrityViolationException', 'org.springframework.dao.DataIntegrityViolationException: could not execute statement; SQL [n/a]; constraint [uk_product_sku]
	at org.springframework.orm.jpa.vendor.HibernateJpaDialect.convertHibernateAccessException(HibernateJpaDialect.java:276)
	at com.shop.inventory.batch.ProductImportJob.importRow(ProductImportJob.java:58)
	at com.shop.inventory.batch.ProductImportJob.run(ProductImportJob.java:37)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', 'f729a0fb33686b1d');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('inventory-service', 'ProductImportJob', TIMESTAMP '2026-12-07 16:25:21', 'ERROR', 'a25d6b29-afff-cfd2-341e-f40b57c700aa', 'batch-job', 'Product import failed for SKU SKU-5114', 'org.springframework.dao.DataIntegrityViolationException', 'org.springframework.dao.DataIntegrityViolationException: could not execute statement; SQL [n/a]; constraint [uk_product_sku]
	at org.springframework.orm.jpa.vendor.HibernateJpaDialect.convertHibernateAccessException(HibernateJpaDialect.java:276)
	at com.shop.inventory.batch.ProductImportJob.importRow(ProductImportJob.java:58)
	at com.shop.inventory.batch.ProductImportJob.run(ProductImportJob.java:37)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', 'f729a0fb33686b1d');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('inventory-service', 'ProductImportJob', TIMESTAMP '2026-12-07 18:10:57', 'ERROR', 'f42d47cc-00d4-af59-7427-3ca3287d06ca', 'system', 'Product import failed for SKU SKU-9317', 'org.springframework.dao.DataIntegrityViolationException', 'org.springframework.dao.DataIntegrityViolationException: could not execute statement; SQL [n/a]; constraint [uk_product_sku]
	at org.springframework.orm.jpa.vendor.HibernateJpaDialect.convertHibernateAccessException(HibernateJpaDialect.java:276)
	at com.shop.inventory.batch.ProductImportJob.importRow(ProductImportJob.java:58)
	at com.shop.inventory.batch.ProductImportJob.run(ProductImportJob.java:37)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', 'f729a0fb33686b1d');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('order-service', 'OrderRepository', TIMESTAMP '2026-12-07 18:23:16', 'ERROR', '43e42caf-8181-a8cc-3691-47eb89a2688b', 'anowak', 'Order search failed for customer CUST-170', 'java.sql.SQLSyntaxErrorException', 'java.sql.SQLSyntaxErrorException: Unknown column ''o.delivery_region'' in ''where clause''
	at com.mysql.cj.jdbc.exceptions.SQLError.createSQLException(SQLError.java:121)
	at com.shop.order.repository.OrderSearchRepository.findByRegion(OrderSearchRepository.java:64)
	at com.shop.order.service.OrderQueryService.search(OrderQueryService.java:33)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '2ddd0d490ceff7d9');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('payment-service', 'PaymentGatewayClient', TIMESTAMP '2026-12-08 02:45:09', 'ERROR', '877409a9-77d2-1e02-ff01-cf99988c24c9', 'mwisniewska', 'Payment authorisation timed out for order ORD-82512', 'java.net.SocketTimeoutException', 'java.net.SocketTimeoutException: Read timed out
	at java.base/sun.nio.ch.NioSocketImpl.timedRead(NioSocketImpl.java:288)
	at com.shop.payment.client.PaymentGatewayClient.authorise(PaymentGatewayClient.java:95)
	at com.shop.payment.service.PaymentService.authorise(PaymentService.java:58)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '599d93ec43dcfca9');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('payment-service', 'PaymentService', TIMESTAMP '2026-12-08 05:32:59', 'ERROR', '11a72609-5edd-bbbf-a959-76636daa2e68', 'kwojcik', 'Capture rejected for payment PAY-11658', 'java.lang.IllegalStateException', 'java.lang.IllegalStateException: Payment already captured; cannot capture twice
	at com.shop.payment.model.Payment.capture(Payment.java:73)
	at com.shop.payment.service.PaymentService.capture(PaymentService.java:91)
	at com.shop.payment.listener.OrderShippedListener.onEvent(OrderShippedListener.java:29)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '5a2e32d4f9b46581');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('inventory-service', 'StockAllocator', TIMESTAMP '2026-12-08 05:57:33', 'ERROR', 'dd2467ac-778e-edb3-693d-ffbc6c6fa611', 'system', 'Stock allocation failed for order ORD-17100', 'java.lang.ArrayIndexOutOfBoundsException', 'java.lang.ArrayIndexOutOfBoundsException: Index 3 out of bounds for length 3
	at com.shop.inventory.service.StockAllocator.allocate(StockAllocator.java:112)
	at com.shop.inventory.service.InventoryService.reserve(InventoryService.java:66)
	at com.shop.inventory.listener.OrderCreatedListener.onEvent(OrderCreatedListener.java:24)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', 'bcf1d57524fd83ff');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('order-service', 'OrderController', TIMESTAMP '2026-12-08 11:25:08', 'ERROR', '4ca415ea-8dfa-6a56-d12d-bc9aaaf91531', 'system', 'Failed to calculate order total for order ORD-23577', 'java.lang.NullPointerException', 'java.lang.NullPointerException: Cannot invoke "java.math.BigDecimal.multiply(java.math.BigDecimal)" because the return value of "com.shop.order.model.OrderLine.getUnitPrice()" is null
	at com.shop.order.service.OrderService.calculateTotal(OrderService.java:87)
	at com.shop.order.service.OrderService.checkout(OrderService.java:52)
	at com.shop.order.web.OrderController.checkout(OrderController.java:41)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '8ae08cc2ae60f43f');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('inventory-service', 'StockAllocator', TIMESTAMP '2026-12-08 11:29:41', 'ERROR', 'aefcfad8-efc8-9849-b3aa-7efe4458a885', 'system', 'Stock allocation failed for order ORD-19358', 'java.lang.ArrayIndexOutOfBoundsException', 'java.lang.ArrayIndexOutOfBoundsException: Index 3 out of bounds for length 3
	at com.shop.inventory.service.StockAllocator.allocate(StockAllocator.java:112)
	at com.shop.inventory.service.InventoryService.reserve(InventoryService.java:66)
	at com.shop.inventory.listener.OrderCreatedListener.onEvent(OrderCreatedListener.java:24)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', 'bcf1d57524fd83ff');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('inventory-service', 'ProductImportJob', TIMESTAMP '2026-12-08 11:49:53', 'ERROR', '7c5308bf-6f92-f25e-45df-16b6382c043f', 'jkowalski', 'Product import failed for SKU SKU-7624', 'org.springframework.dao.DataIntegrityViolationException', 'org.springframework.dao.DataIntegrityViolationException: could not execute statement; SQL [n/a]; constraint [uk_product_sku]
	at org.springframework.orm.jpa.vendor.HibernateJpaDialect.convertHibernateAccessException(HibernateJpaDialect.java:276)
	at com.shop.inventory.batch.ProductImportJob.importRow(ProductImportJob.java:58)
	at com.shop.inventory.batch.ProductImportJob.run(ProductImportJob.java:37)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', 'f729a0fb33686b1d');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('payment-service', 'PaymentGatewayClient', TIMESTAMP '2026-12-08 14:16:43', 'ERROR', '60e7a113-ec1b-8ca1-f91e-1d4c1ff49b78', 'jkowalski', 'Payment authorisation timed out for order ORD-82357', 'java.net.SocketTimeoutException', 'java.net.SocketTimeoutException: Read timed out
	at java.base/sun.nio.ch.NioSocketImpl.timedRead(NioSocketImpl.java:288)
	at com.shop.payment.client.PaymentGatewayClient.authorise(PaymentGatewayClient.java:95)
	at com.shop.payment.service.PaymentService.authorise(PaymentService.java:58)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '599d93ec43dcfca9');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('order-service', 'ShippingClient', TIMESTAMP '2026-12-08 18:48:52', 'ERROR', 'c37459ee-f50b-ea63-371e-cd7b27cd8130', 'mwisniewska', 'Shipping label request rejected for order ORD-23396', 'org.springframework.web.client.HttpClientErrorException$Unauthorized', 'org.springframework.web.client.HttpClientErrorException$Unauthorized: 401 Unauthorized: "{\"error\":\"invalid_token\"}"
	at org.springframework.web.client.DefaultResponseErrorHandler.handleError(DefaultResponseErrorHandler.java:106)
	at com.shop.order.client.ShippingClient.createLabel(ShippingClient.java:48)
	at com.shop.order.service.FulfilmentService.ship(FulfilmentService.java:71)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '66378be23be379a9');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('order-service', 'OrderController', TIMESTAMP '2026-12-08 21:41:10', 'ERROR', '20a04502-6e06-8097-25e9-79778d7248e2', 'jkowalski', 'Failed to calculate order total for order ORD-50404', 'java.lang.NullPointerException', 'java.lang.NullPointerException: Cannot invoke "java.math.BigDecimal.multiply(java.math.BigDecimal)" because the return value of "com.shop.order.model.OrderLine.getUnitPrice()" is null
	at com.shop.order.service.OrderService.calculateTotal(OrderService.java:87)
	at com.shop.order.service.OrderService.checkout(OrderService.java:52)
	at com.shop.order.web.OrderController.checkout(OrderController.java:41)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '8ae08cc2ae60f43f');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('order-service', 'OrderController', TIMESTAMP '2026-12-09 06:17:36', 'ERROR', '1bac27a7-b386-f7a4-c991-603f28c13091', 'pzielinski', 'Failed to calculate order total for order ORD-15075', 'java.lang.NullPointerException', 'java.lang.NullPointerException: Cannot invoke "java.math.BigDecimal.multiply(java.math.BigDecimal)" because the return value of "com.shop.order.model.OrderLine.getUnitPrice()" is null
	at com.shop.order.service.OrderService.calculateTotal(OrderService.java:87)
	at com.shop.order.service.OrderService.checkout(OrderService.java:52)
	at com.shop.order.web.OrderController.checkout(OrderController.java:41)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '8ae08cc2ae60f43f');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('payment-service', 'PaymentGatewayClient', TIMESTAMP '2026-12-09 07:12:30', 'ERROR', 'b0cc1b3b-9793-b9b4-1374-814632c5bd89', 'batch-job', 'Payment authorisation timed out for order ORD-92213', 'java.net.SocketTimeoutException', 'java.net.SocketTimeoutException: Read timed out
	at java.base/sun.nio.ch.NioSocketImpl.timedRead(NioSocketImpl.java:288)
	at com.shop.payment.client.PaymentGatewayClient.authorise(PaymentGatewayClient.java:95)
	at com.shop.payment.service.PaymentService.authorise(PaymentService.java:58)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '599d93ec43dcfca9');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('order-service', 'OrderController', TIMESTAMP '2026-12-09 07:15:09', 'ERROR', '15ed6269-1429-6c07-f26b-4776913e4de2', 'system', 'Failed to calculate order total for order ORD-73699', 'java.lang.NullPointerException', 'java.lang.NullPointerException: Cannot invoke "java.math.BigDecimal.multiply(java.math.BigDecimal)" because the return value of "com.shop.order.model.OrderLine.getUnitPrice()" is null
	at com.shop.order.service.OrderService.calculateTotal(OrderService.java:87)
	at com.shop.order.service.OrderService.checkout(OrderService.java:52)
	at com.shop.order.web.OrderController.checkout(OrderController.java:41)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '8ae08cc2ae60f43f');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('order-service', 'ShippingClient', TIMESTAMP '2026-12-09 11:21:57', 'ERROR', '4f2d4796-81d2-c7de-4ce1-eb90e6697833', 'system', 'Shipping label request rejected for order ORD-63528', 'org.springframework.web.client.HttpClientErrorException$Unauthorized', 'org.springframework.web.client.HttpClientErrorException$Unauthorized: 401 Unauthorized: "{\"error\":\"invalid_token\"}"
	at org.springframework.web.client.DefaultResponseErrorHandler.handleError(DefaultResponseErrorHandler.java:106)
	at com.shop.order.client.ShippingClient.createLabel(ShippingClient.java:48)
	at com.shop.order.service.FulfilmentService.ship(FulfilmentService.java:71)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '66378be23be379a9');
INSERT INTO error_event (app_name, component, occurred_at, log_level, correlation_id, user_id, message, exception_class, stack_trace, fingerprint) VALUES ('order-service', 'OrderRepository', TIMESTAMP '2026-12-09 15:29:29', 'ERROR', '958ca9ba-0cd6-20c2-0ea2-622b504867ba', 'pzielinski', 'Order search failed for customer CUST-973', 'java.sql.SQLSyntaxErrorException', 'java.sql.SQLSyntaxErrorException: Unknown column ''o.delivery_region'' in ''where clause''
	at com.mysql.cj.jdbc.exceptions.SQLError.createSQLException(SQLError.java:121)
	at com.shop.order.repository.OrderSearchRepository.findByRegion(OrderSearchRepository.java:64)
	at com.shop.order.service.OrderQueryService.search(OrderQueryService.java:33)
	at org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:885)', '2ddd0d490ceff7d9');

-- AI insights for the analysed groups
INSERT INTO ai_insight (fingerprint, summary, root_cause, suggested_fix, severity, confidence, model, created_at) VALUES ('2ddd0d490ceff7d9', 'Order search queries a column that does not exist.', 'OrderSearchRepository.findByRegion references o.delivery_region, but the database migration that adds this column has not been applied in this environment.', 'Apply the pending migration that adds delivery_region, or update the query to use the existing shipping_region column. Add a startup schema check to catch this earlier.', 'MEDIUM', 0.91, 'demo-seed', TIMESTAMP '2026-12-01 12:11:56');
INSERT INTO ai_insight (fingerprint, summary, root_cause, suggested_fix, severity, confidence, model, created_at) VALUES ('bcf1d57524fd83ff', 'Stock allocation reads past the end of the warehouse list.', 'StockAllocator.allocate loops with i <= warehouses.size() instead of i < warehouses.size(), so it fails whenever every warehouse is checked.', 'Change the loop condition to i < warehouses.size(), or iterate with a for-each loop. Add a unit test where no warehouse has enough stock.', 'HIGH', 0.88, 'demo-seed', TIMESTAMP '2026-12-01 16:50:05');
INSERT INTO ai_insight (fingerprint, summary, root_cause, suggested_fix, severity, confidence, model, created_at) VALUES ('599d93ec43dcfca9', 'Payment authorisation times out waiting for the payment gateway.', 'PaymentGatewayClient uses a 2-second read timeout, while the gateway regularly needs 3 to 4 seconds at peak load. Requests are retried without backoff, which adds load.', 'Raise the read timeout to 5 seconds, add exponential backoff to retries, and add a circuit breaker so checkout fails fast when the gateway is down.', 'CRITICAL', 0.78, 'demo-seed', TIMESTAMP '2026-12-01 18:57:08');
INSERT INTO ai_insight (fingerprint, summary, root_cause, suggested_fix, severity, confidence, model, created_at) VALUES ('8ae08cc2ae60f43f', 'Checkout fails because an order line has no unit price.', 'OrderService.calculateTotal multiplies the unit price without checking for null. Order lines created from discontinued products are saved without a price, so getUnitPrice() returns null.', 'Validate that every order line has a price when it is created, and reject checkout with a clear message if a price is missing. In calculateTotal, guard against null with Objects.requireNonNull or a domain exception.', 'HIGH', 0.86, 'demo-seed', TIMESTAMP '2026-12-04 12:51:16');

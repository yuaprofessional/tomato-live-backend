CREATE TABLE IF NOT EXISTS actors (
  id CHAR(36) PRIMARY KEY, role VARCHAR(20) NOT NULL, name VARCHAR(120) NOT NULL DEFAULT '', created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  INDEX actors_role_idx(role)
) ENGINE=InnoDB;
CREATE TABLE IF NOT EXISTS riders (
  actor_id CHAR(36) PRIMARY KEY, capacity INT NOT NULL, lat DOUBLE NULL, lng DOUBLE NULL, location_at TIMESTAMP(3) NULL,
  CONSTRAINT rider_actor_fk FOREIGN KEY(actor_id) REFERENCES actors(id)
) ENGINE=InnoDB;
CREATE TABLE IF NOT EXISTS orders (
  id CHAR(36) PRIMARY KEY, customer_id CHAR(36) NOT NULL, restaurant_id CHAR(36) NOT NULL, status VARCHAR(24) NOT NULL,
  total DECIMAL(10,2) NOT NULL, delivery_lat DOUBLE NOT NULL, delivery_lng DOUBLE NOT NULL, idempotency_key VARCHAR(160) NOT NULL,
  created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3), updated_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  UNIQUE KEY order_idempotency_uq(customer_id,idempotency_key), INDEX orders_customer_idx(customer_id,created_at),
  CONSTRAINT order_customer_fk FOREIGN KEY(customer_id) REFERENCES actors(id), CONSTRAINT order_restaurant_fk FOREIGN KEY(restaurant_id) REFERENCES actors(id)
) ENGINE=InnoDB;
CREATE TABLE IF NOT EXISTS dispatch_jobs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY, order_id CHAR(36) NOT NULL UNIQUE, available_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3), attempts INT NOT NULL DEFAULT 0,
  INDEX dispatch_ready_idx(available_at), CONSTRAINT dispatch_order_fk FOREIGN KEY(order_id) REFERENCES orders(id)
) ENGINE=InnoDB;
CREATE TABLE IF NOT EXISTS offers (
  id CHAR(36) PRIMARY KEY, order_id CHAR(36) NOT NULL, rider_id CHAR(36) NOT NULL, state VARCHAR(16) NOT NULL,
  expires_at TIMESTAMP(3) NOT NULL, created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  INDEX offers_rider_state_idx(rider_id,state), INDEX offers_order_state_idx(order_id,state),
  CONSTRAINT offer_order_fk FOREIGN KEY(order_id) REFERENCES orders(id), CONSTRAINT offer_rider_fk FOREIGN KEY(rider_id) REFERENCES riders(actor_id)
) ENGINE=InnoDB;
CREATE TABLE IF NOT EXISTS assignments (
  order_id CHAR(36) PRIMARY KEY, rider_id CHAR(36) NOT NULL, assigned_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3), finished_at TIMESTAMP(3) NULL,
  INDEX assignment_rider_active_idx(rider_id,finished_at), CONSTRAINT assignment_order_fk FOREIGN KEY(order_id) REFERENCES orders(id),
  CONSTRAINT assignment_rider_fk FOREIGN KEY(rider_id) REFERENCES riders(actor_id)
) ENGINE=InnoDB;
CREATE TABLE IF NOT EXISTS payment_events (
  event_id VARCHAR(160) PRIMARY KEY, order_id CHAR(36) NOT NULL, received_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  CONSTRAINT payment_order_fk FOREIGN KEY(order_id) REFERENCES orders(id)
) ENGINE=InnoDB;
CREATE TABLE IF NOT EXISTS order_events (
  id BIGINT AUTO_INCREMENT PRIMARY KEY, order_id CHAR(36) NOT NULL, type VARCHAR(40) NOT NULL, data JSON NOT NULL,
  created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3), INDEX order_event_idx(order_id,id), CONSTRAINT event_order_fk FOREIGN KEY(order_id) REFERENCES orders(id)
) ENGINE=InnoDB;


/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!50503 SET NAMES utf8mb4 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;
DROP TABLE IF EXISTS `application_history`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `application_history` (
  `history_id` bigint NOT NULL AUTO_INCREMENT,
  `application_id` bigint NOT NULL,
  `action` varchar(50) NOT NULL,
  `old_status` varchar(40) DEFAULT NULL,
  `new_status` varchar(40) NOT NULL,
  `performed_by` varchar(60) NOT NULL,
  `performed_at` datetime NOT NULL,
  `remarks` varchar(500) DEFAULT NULL,
  PRIMARY KEY (`history_id`),
  KEY `idx_history_app` (`application_id`),
  CONSTRAINT `fk_history_app` FOREIGN KEY (`application_id`) REFERENCES `loan_application` (`application_id`)
) ENGINE=InnoDB AUTO_INCREMENT=17 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
DROP TABLE IF EXISTS `customer`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `customer` (
  `customer_id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(100) NOT NULL,
  `date_of_birth` date NOT NULL,
  `mobile` char(10) NOT NULL,
  `created_at` timestamp NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`customer_id`),
  UNIQUE KEY `mobile` (`mobile`)
) ENGINE=InnoDB AUTO_INCREMENT=6 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
DROP TABLE IF EXISTS `disbursement`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `disbursement` (
  `disbursement_id` bigint NOT NULL AUTO_INCREMENT,
  `application_id` bigint NOT NULL,
  `reference` varchar(60) NOT NULL,
  `amount` decimal(14,2) NOT NULL,
  `disbursed_at` datetime NOT NULL,
  PRIMARY KEY (`disbursement_id`),
  UNIQUE KEY `application_id` (`application_id`),
  UNIQUE KEY `reference` (`reference`),
  CONSTRAINT `fk_disb_app` FOREIGN KEY (`application_id`) REFERENCES `loan_application` (`application_id`)
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
DROP TABLE IF EXISTS `loan_application`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `loan_application` (
  `application_id` bigint NOT NULL AUTO_INCREMENT,
  `application_number` varchar(30) NOT NULL,
  `customer_id` bigint NOT NULL,
  `product` enum('PERSONAL','EDUCATION') NOT NULL,
  `branch_code` varchar(20) NOT NULL DEFAULT 'CHN001',
  `branch_name` varchar(100) NOT NULL DEFAULT 'Chennai Main Branch',
  `requested_amount` decimal(14,2) NOT NULL,
  `tenure_months` int NOT NULL,
  `monthly_income` decimal(14,2) NOT NULL,
  `existing_monthly_obligations` decimal(14,2) NOT NULL DEFAULT '0.00',
  `annual_interest_rate` decimal(6,3) NOT NULL,
  `proposed_emi` decimal(14,2) DEFAULT NULL,
  `foir_percentage` decimal(7,3) DEFAULT NULL,
  `eligible` tinyint(1) NOT NULL DEFAULT '0',
  `eligibility_reasons` text,
  `status` enum('DRAFT','UNDER_REVIEW','APPROVED','REJECTED','DISBURSED','CORE_BANKING_PUSH','EXIT') NOT NULL DEFAULT 'DRAFT',
  `created_at` timestamp NULL DEFAULT CURRENT_TIMESTAMP,
  `submitted_at` datetime DEFAULT NULL,
  `decided_at` datetime DEFAULT NULL,
  `reviewer_code` varchar(40) DEFAULT NULL,
  `decision_reason` varchar(500) DEFAULT NULL,
  PRIMARY KEY (`application_id`),
  UNIQUE KEY `application_number` (`application_number`),
  KEY `idx_status_submitted` (`status`,`submitted_at`),
  KEY `idx_customer_product` (`customer_id`,`product`,`status`),
  CONSTRAINT `fk_loan_customer` FOREIGN KEY (`customer_id`) REFERENCES `customer` (`customer_id`)
) ENGINE=InnoDB AUTO_INCREMENT=6 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
DROP TABLE IF EXISTS `ng_core_banking`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ng_core_banking` (
  `core_id` bigint NOT NULL AUTO_INCREMENT,
  `customer_id` bigint NOT NULL,
  `application_id` bigint NOT NULL,
  `customer_name` varchar(100) NOT NULL,
  `address` varchar(300) NOT NULL DEFAULT 'NOT PROVIDED',
  `date_of_birth` date NOT NULL,
  `kyc_details` varchar(300) NOT NULL DEFAULT 'PENDING - SIMULATED',
  `approved_amount` decimal(14,2) NOT NULL,
  `disbursed_amount` decimal(14,2) NOT NULL,
  `disbursed_date` date NOT NULL,
  `pushed_at` datetime NOT NULL,
  PRIMARY KEY (`core_id`),
  UNIQUE KEY `application_id` (`application_id`),
  KEY `fk_core_customer` (`customer_id`),
  CONSTRAINT `fk_core_app` FOREIGN KEY (`application_id`) REFERENCES `loan_application` (`application_id`),
  CONSTRAINT `fk_core_customer` FOREIGN KEY (`customer_id`) REFERENCES `customer` (`customer_id`)
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
DROP TABLE IF EXISTS `outbox_event`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `outbox_event` (
  `event_id` bigint NOT NULL AUTO_INCREMENT,
  `application_id` bigint NOT NULL,
  `event_type` varchar(50) NOT NULL,
  `payload` json NOT NULL,
  `status` varchar(20) NOT NULL DEFAULT 'PENDING',
  `retry_count` int NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `next_attempt_at` datetime DEFAULT NULL,
  `processed_at` datetime DEFAULT NULL,
  `error_message` varchar(1000) DEFAULT NULL,
  PRIMARY KEY (`event_id`),
  UNIQUE KEY `uq_application_event` (`application_id`,`event_type`),
  KEY `idx_outbox_status` (`status`,`next_attempt_at`),
  CONSTRAINT `fk_outbox_application` FOREIGN KEY (`application_id`) REFERENCES `loan_application` (`application_id`),
  CONSTRAINT `chk_outbox_status` CHECK ((`status` in (_utf8mb4'PENDING',_utf8mb4'PROCESSING',_utf8mb4'SUCCESS',_utf8mb4'FAILED'))),
  CONSTRAINT `chk_retry_count` CHECK ((`retry_count` >= 0))
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
DROP TABLE IF EXISTS `product_rules`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `product_rules` (
  `product` varchar(20) NOT NULL,
  `min_amount` decimal(14,2) NOT NULL,
  `max_amount` decimal(14,2) NOT NULL,
  `min_tenure` int NOT NULL,
  `max_tenure` int NOT NULL,
  `min_income` decimal(14,2) NOT NULL,
  `annual_interest_rate` decimal(6,3) NOT NULL,
  `max_foir` decimal(5,2) NOT NULL DEFAULT '50.00',
  `allow_co_borrower` tinyint(1) NOT NULL DEFAULT '0',
  `active` tinyint(1) NOT NULL DEFAULT '1',
  PRIMARY KEY (`product`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
DROP TABLE IF EXISTS `system_alerts`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `system_alerts` (
  `alert_id` bigint NOT NULL AUTO_INCREMENT,
  `application_id` bigint NOT NULL,
  `alert_type` varchar(40) NOT NULL,
  `created_at` datetime NOT NULL,
  PRIMARY KEY (`alert_id`),
  UNIQUE KEY `uq_application_alert` (`application_id`,`alert_type`),
  CONSTRAINT `fk_alert_app` FOREIGN KEY (`application_id`) REFERENCES `loan_application` (`application_id`)
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
DROP TABLE IF EXISTS `utility_run`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `utility_run` (
  `run_id` bigint NOT NULL AUTO_INCREMENT,
  `utility_name` varchar(60) NOT NULL,
  `started_at` datetime NOT NULL,
  `completed_at` datetime DEFAULT NULL,
  `result` varchar(30) DEFAULT NULL,
  `applications_processed` int DEFAULT '0',
  `alerts_created` int DEFAULT '0',
  `error_message` varchar(1000) DEFAULT NULL,
  PRIMARY KEY (`run_id`)
) ENGINE=InnoDB AUTO_INCREMENT=5 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;

INSERT INTO product_rules (product,min_amount,max_amount,min_tenure,max_tenure,min_income,annual_interest_rate,max_foir,allow_co_borrower,active) VALUES ('EDUCATION',100000.00,1000000.00,12,84,15000.00,10.000,50.00,0,1);
INSERT INTO product_rules (product,min_amount,max_amount,min_tenure,max_tenure,min_income,annual_interest_rate,max_foir,allow_co_borrower,active) VALUES ('PERSONAL',50000.00,500000.00,12,60,20000.00,12.000,50.00,1,1);

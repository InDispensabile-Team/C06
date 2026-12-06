-- InDispensabile - Script Ufficiale Database MySQL 8 (InnoDB - ACID)

CREATE DATABASE IF NOT EXISTS indispensabile
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE indispensabile;

CREATE TABLE IF NOT EXISTS `user` (
                                      id INT AUTO_INCREMENT PRIMARY KEY,
                                      username VARCHAR(255) NOT NULL,
    email VARCHAR(255) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL,
    diet_preference VARCHAR(100) NOT NULL DEFAULT 'OMNIVORE',
    temporary_exclusions TEXT NULL,
    failed_login_attempts INT NOT NULL DEFAULT 0,
    lockout_until TIMESTAMP NULL,
    reset_token VARCHAR(255) NULL,
    reset_token_expiry TIMESTAMP NULL,
    onboarding_completed BOOLEAN NOT NULL DEFAULT FALSE
    ) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS allergen (
                                        id INT AUTO_INCREMENT PRIMARY KEY,
                                        name VARCHAR(255) NOT NULL,
    user_id INT NOT NULL,
    CONSTRAINT fk_allergen_user FOREIGN KEY (user_id)
    REFERENCES `user`(id) ON DELETE CASCADE
    ) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS balance (
                                       id INT AUTO_INCREMENT PRIMARY KEY,
                                       total_spent DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    user_id INT NOT NULL UNIQUE,
    CONSTRAINT fk_balance_user FOREIGN KEY (user_id)
    REFERENCES `user`(id) ON DELETE CASCADE
    ) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS food (
                                    id INT AUTO_INCREMENT PRIMARY KEY,
                                    name VARCHAR(255) NOT NULL UNIQUE,
    category VARCHAR(50) NOT NULL,
    unit_type VARCHAR(50) NOT NULL,
    kcal_per_unit DOUBLE NOT NULL,
    CONSTRAINT chk_food_category CHECK (
                                           category IN ('FRUIT','VEGETABLE','MEAT','FISH','DAIRY','CEREAL','LEGUME','SWEETS','BEVERAGE','OTHER')
    ),
    CONSTRAINT chk_food_unit_type CHECK (
                                            unit_type IN ('GRAMS','KILOGRAMS','MILLILITERS','LITERS','PIECES')
    ),
    CONSTRAINT chk_food_kcal CHECK (kcal_per_unit >= 0)
    ) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS pantry_item (
                                           id INT AUTO_INCREMENT PRIMARY KEY,
                                           quantity DOUBLE NOT NULL,
                                           expiration_date DATE NOT NULL,
                                           user_id INT NOT NULL,
                                           food_id INT NOT NULL,
                                           CONSTRAINT chk_pantry_quantity CHECK (quantity >= 0),
    CONSTRAINT fk_pantry_user FOREIGN KEY (user_id)
    REFERENCES `user`(id) ON DELETE CASCADE,
    CONSTRAINT fk_pantry_food FOREIGN KEY (food_id)
    REFERENCES food(id) ON DELETE RESTRICT
    ) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS shopping_list (
                                             id INT AUTO_INCREMENT PRIMARY KEY,
                                             creation_date DATE NOT NULL,
                                             total_spent DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    user_id INT NOT NULL,
    CONSTRAINT chk_shopping_list_status CHECK (
                                                  status IN ('DRAFT','ACTIVE','COMPLETED','CANCELLED')
    ),
    CONSTRAINT fk_shopping_list_user FOREIGN KEY (user_id)
    REFERENCES `user`(id) ON DELETE CASCADE
    ) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS shopping_list_item (
                                                  id INT AUTO_INCREMENT PRIMARY KEY,
                                                  quantity_to_buy DOUBLE NOT NULL,
                                                  is_bought BOOLEAN NOT NULL DEFAULT FALSE,
                                                  shopping_list_id INT NOT NULL,
                                                  food_id INT NOT NULL,
                                                  CONSTRAINT chk_shopping_item_qty CHECK (quantity_to_buy > 0),
    CONSTRAINT fk_shopping_item_list FOREIGN KEY (shopping_list_id)
    REFERENCES shopping_list(id) ON DELETE CASCADE,
    CONSTRAINT fk_shopping_item_food FOREIGN KEY (food_id)
    REFERENCES food(id) ON DELETE RESTRICT
    ) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS expense_record (
                                              id INT AUTO_INCREMENT PRIMARY KEY,
                                              `date` DATE NOT NULL,
                                              amount DECIMAL(10, 2) NOT NULL,
    balance_id INT NOT NULL,
    shopping_list_id INT NULL UNIQUE,
    CONSTRAINT chk_expense_amount CHECK (amount >= 0),
    CONSTRAINT fk_expense_balance FOREIGN KEY (balance_id)
    REFERENCES balance(id) ON DELETE CASCADE,
    CONSTRAINT fk_expense_shopping_list FOREIGN KEY (shopping_list_id)
    REFERENCES shopping_list(id) ON DELETE SET NULL
    ) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS weekly_menu (
                                           id INT AUTO_INCREMENT PRIMARY KEY,
                                           start_date DATE NOT NULL,
                                           end_date DATE NOT NULL,
                                           diet_preference VARCHAR(100) NOT NULL,
    user_id INT NOT NULL,
    CONSTRAINT fk_weekly_menu_user FOREIGN KEY (user_id)
    REFERENCES `user`(id) ON DELETE CASCADE
    ) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS weekly_menu_pantry (
                                                  weekly_menu_id INT NOT NULL,
                                                  pantry_item_id INT NOT NULL,
                                                  PRIMARY KEY (weekly_menu_id, pantry_item_id),
    CONSTRAINT fk_wmp_menu FOREIGN KEY (weekly_menu_id)
    REFERENCES weekly_menu(id) ON DELETE CASCADE,
    CONSTRAINT fk_wmp_pantry FOREIGN KEY (pantry_item_id)
    REFERENCES pantry_item(id) ON DELETE CASCADE
    ) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS meal (
                                    id INT AUTO_INCREMENT PRIMARY KEY,
                                    name VARCHAR(255) NOT NULL,
    recipe_procedure TEXT NULL,
    total_kcal DOUBLE NOT NULL,
    `day` VARCHAR(20) NOT NULL,
    `time` VARCHAR(20) NOT NULL,
    is_consumed BOOLEAN NOT NULL DEFAULT FALSE,
    weekly_menu_id INT NOT NULL,
    CONSTRAINT chk_meal_day CHECK (
                                      `day` IN ('MONDAY','TUESDAY','WEDNESDAY','THURSDAY','FRIDAY','SATURDAY','SUNDAY')
    ),
    CONSTRAINT chk_meal_time CHECK (`time` IN ('LUNCH','DINNER')),
    CONSTRAINT fk_meal_weekly_menu FOREIGN KEY (weekly_menu_id)
    REFERENCES weekly_menu(id) ON DELETE CASCADE
    ) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS recipe_ingredient (
                                                 id INT AUTO_INCREMENT PRIMARY KEY,
                                                 required_quantity DOUBLE NOT NULL,
                                                 meal_id INT NOT NULL,
                                                 food_id INT NOT NULL,
                                                 CONSTRAINT chk_recipe_qty CHECK (required_quantity > 0),
    CONSTRAINT fk_recipe_meal FOREIGN KEY (meal_id)
    REFERENCES meal(id) ON DELETE CASCADE,
    CONSTRAINT fk_recipe_food FOREIGN KEY (food_id)
    REFERENCES food(id) ON DELETE RESTRICT
    ) ENGINE=InnoDB;

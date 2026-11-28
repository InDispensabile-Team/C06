-- Catalogo alimenti base

INSERT IGNORE INTO food (name, category, unit_type, kcal_per_unit) VALUES
('Zucca', 'VEGETABLE', 'GRAMS', 0.26),
('Petto di pollo', 'MEAT', 'GRAMS', 1.65),
('Riso Basmati', 'CEREAL', 'GRAMS', 3.50),
('Panna da cucina', 'DAIRY', 'MILLILITERS', 2.00),
('Latte', 'DAIRY', 'MILLILITERS', 0.46),
('Pane Integrale', 'CEREAL', 'GRAMS', 2.47),
('Pasta', 'CEREAL', 'GRAMS', 3.71),
('Pomodori', 'VEGETABLE', 'GRAMS', 0.18),
('Pistacchi sgusciati', 'OTHER', 'GRAMS', 5.60),
('Uova', 'OTHER', 'PIECES', 78.00),
('Yogurt Greco alla Vaniglia', 'DAIRY', 'GRAMS', 0.95),
('Tonno in scatola', 'FISH', 'GRAMS', 1.98),
('Olio EVO', 'OTHER', 'MILLILITERS', 8.84),
('Lenticchie', 'LEGUME', 'GRAMS', 1.16),
('Mela', 'FRUIT', 'PIECES', 95.00),

-- === FRUTTA (FRUIT) ===
('Banana', 'FRUIT', 'PIECES', 105.00),
('Arancia', 'FRUIT', 'PIECES', 62.00),
('Pera', 'FRUIT', 'PIECES', 100.00),
('Kiwi', 'FRUIT', 'PIECES', 42.00),
('Fragole', 'FRUIT', 'GRAMS', 0.32),
('Mirtilli', 'FRUIT', 'GRAMS', 0.57),
('Uva', 'FRUIT', 'GRAMS', 0.69),
('Pesca', 'FRUIT', 'PIECES', 59.00),
('Limone', 'FRUIT', 'PIECES', 17.00),
('Avocado', 'FRUIT', 'PIECES', 240.00),

-- === VERDURA (VEGETABLE) ===
('Zucchine', 'VEGETABLE', 'GRAMS', 0.17),
('Melanzane', 'VEGETABLE', 'GRAMS', 0.25),
('Peperoni', 'VEGETABLE', 'GRAMS', 0.26),
('Carote', 'VEGETABLE', 'GRAMS', 0.41),
('Spinaci', 'VEGETABLE', 'GRAMS', 0.23),
('Broccoli', 'VEGETABLE', 'GRAMS', 0.34),
('Cavolfiore', 'VEGETABLE', 'GRAMS', 0.25),
('Insalata lattuga', 'VEGETABLE', 'GRAMS', 0.15),
('Rucola', 'VEGETABLE', 'GRAMS', 0.25),
('Patate', 'VEGETABLE', 'GRAMS', 0.77),
('Cipolla', 'VEGETABLE', 'GRAMS', 0.40),
('Aglio', 'VEGETABLE', 'GRAMS', 1.49),
('Funghi champignon', 'VEGETABLE', 'GRAMS', 0.22),
('Cetrioli', 'VEGETABLE', 'GRAMS', 0.15),
('Fagiolini', 'VEGETABLE', 'GRAMS', 0.31),
('Passata di pomodoro', 'VEGETABLE', 'MILLILITERS', 0.30),

-- === CARNE (MEAT) ===
('Fesa di tacchino', 'MEAT', 'GRAMS', 1.10),
('Carne macinata di manzo', 'MEAT', 'GRAMS', 2.50),
('Bistecca di manzo', 'MEAT', 'GRAMS', 1.90),
('Lonza di maiale', 'MEAT', 'GRAMS', 1.43),
('Salsiccia di maiale', 'MEAT', 'GRAMS', 3.04),
('Prosciutto cotto', 'MEAT', 'GRAMS', 1.45),
('Prosciutto crudo', 'MEAT', 'GRAMS', 2.24),
('Bresaola', 'MEAT', 'GRAMS', 1.51),
('Pancetta a cubetti', 'MEAT', 'GRAMS', 4.17),

-- === PESCE (FISH) ===
('Salmone fresco', 'FISH', 'GRAMS', 2.08),
('Salmone affumicato', 'FISH', 'GRAMS', 1.17),
('Filetto di merluzzo', 'FISH', 'GRAMS', 0.82),
('Orata', 'FISH', 'GRAMS', 1.21),
('Sgombro in scatola', 'FISH', 'GRAMS', 2.05),
('Gamberi', 'FISH', 'GRAMS', 0.85),
('Calamari', 'FISH', 'GRAMS', 0.92),

-- === LATTICINI (DAIRY) ===
('Mozzarella', 'DAIRY', 'GRAMS', 2.80),
('Parmigiano Reggiano', 'DAIRY', 'GRAMS', 3.92),
('Ricotta vaccina', 'DAIRY', 'GRAMS', 1.46),
('Burro', 'DAIRY', 'GRAMS', 7.17),
('Yogurt bianco naturale', 'DAIRY', 'GRAMS', 0.61),
('Formaggio spalmabile', 'DAIRY', 'GRAMS', 2.50),
('Scamorza', 'DAIRY', 'GRAMS', 3.34),
('Feta', 'DAIRY', 'GRAMS', 2.64),

-- === CEREALI E DERIVATI (CEREAL) ===
('Pasta integrale', 'CEREAL', 'GRAMS', 3.48),
('Riso Carnaroli', 'CEREAL', 'GRAMS', 3.55),
('Pane bianco', 'CEREAL', 'GRAMS', 2.65),
('Fiocchi di avena', 'CEREAL', 'GRAMS', 3.89),
('Farina 00', 'CEREAL', 'GRAMS', 3.64),
('Couscous', 'CEREAL', 'GRAMS', 3.56),
('Quinoa', 'CEREAL', 'GRAMS', 3.68),
('Fette biscottate', 'CEREAL', 'PIECES', 32.00),
('Piadina', 'CEREAL', 'PIECES', 310.00),
('Gallette di riso', 'CEREAL', 'PIECES', 35.00),

-- === LEGUMI (LEGUME) ===
('Ceci in scatola', 'LEGUME', 'GRAMS', 1.20),
('Fagioli cannellini', 'LEGUME', 'GRAMS', 1.10),
('Fagioli borlotti', 'LEGUME', 'GRAMS', 1.15),
('Piselli surgelati', 'LEGUME', 'GRAMS', 0.81),
('Tofu al naturale', 'LEGUME', 'GRAMS', 0.76),

-- === DOLCI (SWEETS) ===
('Cioccolato fondente 70%', 'SWEETS', 'GRAMS', 5.98),
('Miele', 'SWEETS', 'GRAMS', 3.04),
('Marmellata di fragole', 'SWEETS', 'GRAMS', 2.50),
('Biscotti secchi', 'SWEETS', 'GRAMS', 4.30),
('Zucchero semolato', 'SWEETS', 'GRAMS', 3.87),
('Crema spalmabile alle nocciole', 'SWEETS', 'GRAMS', 5.39),

-- === BEVANDE (BEVERAGE) ===
('Acqua naturale', 'BEVERAGE', 'MILLILITERS', 0.00),
('Succo di arancia', 'BEVERAGE', 'MILLILITERS', 0.45),
('Bevanda di avena', 'BEVERAGE', 'MILLILITERS', 0.46),
('Bevanda di soia', 'BEVERAGE', 'MILLILITERS', 0.33),
('Caffe espresso', 'BEVERAGE', 'MILLILITERS', 0.02),
('Te verde', 'BEVERAGE', 'MILLILITERS', 0.01),

-- === ALTRO (OTHER) ===
('Mandorle', 'OTHER', 'GRAMS', 5.79),
('Noci sgusciate', 'OTHER', 'GRAMS', 6.54),
('Burro di arachidi', 'OTHER', 'GRAMS', 5.88),
('Pesto alla genovese', 'OTHER', 'GRAMS', 4.50),
('Salsa di soia', 'OTHER', 'MILLILITERS', 0.53),
('Aceto balsamico', 'OTHER', 'MILLILITERS', 0.88),
('Sale fino', 'OTHER', 'GRAMS', 0.00);

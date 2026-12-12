-- ============================================================================
-- V2: Clean Master Data Seed (PostgreSQL)
--     Roles, Single Admin User, Products, Raw Materials, BOMs, Suppliers,
--     Customers, Default Opening Stock & Sequence Resets
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. Roles (6 Active ERP Roles)
-- ----------------------------------------------------------------------------
INSERT INTO roles (id, name, description, created_at, updated_at) VALUES
(1, 'ADMIN', 'Full system administration and access to all ERP modules', '2026-11-26 11:38:08.342560', '2026-11-26 11:38:08.342560'),
(2, 'MANAGER', 'View dashboard, reports, operations, and approve orders/BOMs', '2026-11-26 11:38:08.342560', '2026-11-26 11:38:08.342560'),
(3, 'SALES', 'Manage customers, sales orders, and product deliveries', '2026-11-26 11:38:08.342560', '2026-11-26 11:38:08.342560'),
(4, 'PRODUCTION', 'Manage production orders, BOM execution, material consumption, and finished goods output', '2026-11-26 11:38:08.342560', '2026-11-26 11:38:08.342560'),
(5, 'WAREHOUSE', 'Manage warehouses, inventory, stock movements, goods receipt, and material issuance', '2026-11-26 11:38:08.342560', '2026-11-26 11:38:08.342560'),
(6, 'QA', 'Quality Assurance Team - inspects completed production batches before warehouse stocking', '2026-11-29 15:44:11.961788', '2026-11-29 15:44:11.961788');

-- ----------------------------------------------------------------------------
-- 2. Default System Administrator User (Only 1 User: admin / Admin@123)
-- ----------------------------------------------------------------------------
INSERT INTO users (id, employee_code, username, email, password_hash, full_name, first_name, last_name, gender, date_of_birth, phone, personal_email, department, designation, joining_date, leaving_date, address, active, token_version, last_login_at, created_at, updated_at) VALUES
(1, 'E-001', 'admin', 'admin@voltcraft.com', '$2a$12$5Ig1wNVLjyeoMqvKXt7yUeSqM8SI4rKePQ.9a9mKO7P4mj8hiDZei', 'System Administrator', 'System', 'Administrator', 'OTHER', NULL, '+91-9000000000', NULL, 'System Administrator', 'System Administrator', '2026-01-01', NULL, 'Chakan MIDC Phase II, Pune, Maharashtra', TRUE, 0, NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO user_roles (user_id, role_id) VALUES (1, 1);

-- ----------------------------------------------------------------------------
-- 3. Product Categories, Units of Measure & Default Warehouse
-- ----------------------------------------------------------------------------
INSERT INTO categories (id, name, description, active, created_at, updated_at) VALUES
(1, 'LED Bulb', 'Energy-efficient LED bulbs from 0.5W night lamps to 15W high-lumen bulbs', TRUE, '2026-11-29 09:30:22.656263', '2026-11-29 09:30:22.656263'),
(2, 'TV', 'HD Ready, Full HD, and 4K UHD Smart LED Televisions', TRUE, '2026-11-29 09:30:22.656263', '2026-11-29 09:30:22.656263'),
(3, 'Fan', 'Ceiling fans, energy-saving BLDC ceiling fans, and high-speed table fans', TRUE, '2026-11-29 09:30:22.656263', '2026-11-29 09:30:22.656263'),
(4, 'Induction Cooktop', 'High-efficiency electromagnetic induction cooktops (1800W to 2200W)', TRUE, '2026-11-29 09:30:22.656263', '2026-11-29 09:30:22.656263'),
(5, 'Extension Board', 'Multi-socket surge-protected and heavy-duty extension boards', TRUE, '2026-11-29 09:30:22.656263', '2026-11-29 09:30:22.656263'),
(6, 'Raw Materials', 'Electronic components, LED COBs, wires, panels, motors, coils, sockets, and enclosures', TRUE, '2026-11-29 09:30:22.656263', '2026-11-29 09:30:22.656263');

INSERT INTO units (id, name, symbol, description, active, created_at, updated_at) VALUES
(1, 'Kilogram', 'Kg', 'Standard metric unit of mass', TRUE, '2026-11-26 11:38:08.345978', '2026-11-29 09:40:18.703997'),
(2, 'Gram', 'g', 'Sub-unit of kilogram (1/1000 Kg)', TRUE, '2026-11-26 11:38:08.345978', '2026-11-29 09:40:18.711100'),
(3, 'Litre', 'L', 'Standard metric unit of volume', TRUE, '2026-11-26 11:38:08.345978', '2026-11-29 09:40:18.712528'),
(4, 'Piece', 'pcs', 'Discrete countable item unit', TRUE, '2026-11-26 11:38:08.345978', '2026-11-29 09:40:18.713693'),
(5, 'Meter', 'm', 'Standard metric unit of length', TRUE, '2026-11-26 11:38:08.345978', '2026-11-29 09:40:18.721065');

INSERT INTO warehouses (id, warehouse_code, name, location, description, active, created_at, updated_at) VALUES
(1, 'WH-01', 'Pune', 'Chakan MIDC Phase II, Pune, Maharashtra', 'Primary Pune electronics manufacturing & component warehouse', TRUE, '2026-11-29 09:30:22.663712', '2026-11-29 09:50:04.227926');

-- ----------------------------------------------------------------------------
-- 4. Raw Materials (22 items)
-- ----------------------------------------------------------------------------
INSERT INTO products (id, product_code, name, product_family, variant_name, brand, specifications, warranty_months, hsn_code, category_id, unit_id, description, selling_price, cost_price, minimum_stock, product_type, active, created_at, updated_at) VALUES
(1, 'RM-001', 'LED COB Module 0.5W', 'LED Bulb', '0.5W Night COB', 'LuminaSemi', '0.5W Warm/Cool SMD LED COB Chip', 0, '8541', 6, 4, '0.5W LED COB emitter for 0.5W night bulb', 0.00, 6.00, 150.0000, 'RAW_MATERIAL', TRUE, '2026-11-29 09:30:22.687538', '2026-11-29 09:50:04.317435'),
(2, 'RM-002', 'LED COB Module (9W/12W/15W)', 'LED Bulb', 'High-Lumen COB', 'LuminaSemi', '2835 Aluminum MCPCB High-Lumen LED COB', 0, '8541', 6, 4, 'High-efficiency LED COB module for 9W, 12W & 15W bulbs', 0.00, 22.00, 200.0000, 'RAW_MATERIAL', TRUE, '2026-11-29 09:30:22.699580', '2026-11-29 09:50:04.317435'),
(3, 'RM-003', 'LED Driver Circuit PCB', 'LED Bulb', '220V Surge Protected', 'LuminaSemi', 'Constant-current 4kV surge protected driver', 0, '8504', 6, 4, 'Internal power driver PCB for LED bulbs', 0.00, 18.00, 250.0000, 'RAW_MATERIAL', TRUE, '2026-11-29 09:30:22.701930', '2026-11-29 09:50:04.317435'),
(4, 'RM-004', 'Bulb Diffuser & B22 Cap Housing', 'LED Bulb', 'Polycarbonate B22', 'SafeVolt', 'Thermal aluminum body + polycarbonate diffuser + B22 cap', 0, '8539', 6, 4, 'Complete bulb shell and heat sink housing', 0.00, 12.00, 250.0000, 'RAW_MATERIAL', TRUE, '2026-11-29 09:30:22.703434', '2026-11-29 09:50:04.317435'),
(5, 'RM-005', 'Insulated Copper Hook-up Wire', 'Wiring', '0.75 sqmm Copper', 'SafeVolt', 'Flame-retardant multi-strand pure copper wire', 0, '8544', 6, 5, 'Internal electrical connecting wire measured in meters', 0.00, 14.00, 100.0000, 'RAW_MATERIAL', TRUE, '2026-11-29 09:30:22.705089', '2026-11-29 09:50:04.317435'),
(6, 'RM-006', '32-Inch HD Ready LED Display Panel', 'TV', '32 Inch IPS', 'OptiView', '1366x768 60Hz A+ Grade Open Cell Panel', 0, '8529', 6, 4, 'LED open-cell panel for 32-inch TV', 0.00, 5200.00, 15.0000, 'RAW_MATERIAL', TRUE, '2026-11-29 09:30:22.706904', '2026-11-29 09:50:04.317435'),
(7, 'RM-007', '43-Inch 4K UHD LED Display Panel', 'TV', '43 Inch 4K IPS', 'OptiView', '3840x2160 60Hz A+ Grade Open Cell Panel', 0, '8529', 6, 4, 'LED open-cell panel for 43-inch Smart TV', 0.00, 9400.00, 12.0000, 'RAW_MATERIAL', TRUE, '2026-11-29 09:30:22.709576', '2026-11-29 09:50:04.317435'),
(8, 'RM-008', '50-Inch 4K HDR10 LED Panel', 'TV', '50 Inch VA HDR10', 'OptiView', '3840x2160 60Hz HDR10 Open Cell Panel', 0, '8529', 6, 4, 'LED open-cell panel for 50-inch Smart TV', 0.00, 13000.00, 10.0000, 'RAW_MATERIAL', TRUE, '2026-11-29 09:30:22.711634', '2026-11-29 09:50:04.317435'),
(9, 'RM-009', '55-Inch 4K QLED Display Panel', 'TV', '55 Inch QLED', 'OptiView', '3840x2160 60Hz Dolby Vision Panel', 0, '8529', 6, 4, 'QLED panel for 55-inch Smart TV', 0.00, 17500.00, 8.0000, 'RAW_MATERIAL', TRUE, '2026-11-29 09:30:22.715146', '2026-11-29 09:50:04.317435'),
(10, 'RM-010', 'Smart TV Android Mainboard & WiFi', 'TV', '2GB/16GB Quad-Core', 'LuminaSemi', '3x HDMI, 2x USB, Dual-Band WiFi, Bluetooth', 0, '8529', 6, 4, 'Smart TV controller motherboard', 0.00, 2200.00, 30.0000, 'RAW_MATERIAL', TRUE, '2026-11-29 09:30:22.716841', '2026-11-29 09:50:04.317435'),
(11, 'RM-011', 'TV Power Supply, Speakers & Bezel Kit', 'TV', 'SMPS + 20W Audio', 'OptiView', 'SMPS board, 20W stereo speakers, stand, remote', 0, '8529', 6, 4, 'TV cabinet, speakers, power board, and remote kit', 0.00, 1500.00, 30.0000, 'RAW_MATERIAL', TRUE, '2026-11-29 09:30:22.718671', '2026-11-29 09:50:04.317435'),
(12, 'RM-012', 'AC Copper Stator Ceiling Fan Motor', 'Fan', '75W Copper Winding', 'BharatMotors', '100% copper winding, double ball bearing', 0, '8501', 6, 4, 'Standard AC ceiling fan motor assembly', 0.00, 620.00, 40.0000, 'RAW_MATERIAL', TRUE, '2026-11-29 09:30:22.720602', '2026-11-29 09:50:04.317435'),
(13, 'RM-013', 'BLDC Motor & RF Remote Controller Kit', 'Fan', '28W Brushless DC', 'BharatMotors', '5-Star BEE Neodymium BLDC motor + RF remote PCB', 0, '8501', 6, 4, 'Brushless DC motor and smart remote controller', 0.00, 1280.00, 35.0000, 'RAW_MATERIAL', TRUE, '2026-11-29 09:30:22.722361', '2026-11-29 09:50:04.317435'),
(14, 'RM-014', 'Table Fan Motor, Stand & Grill Assembly', 'Fan', '55W Oscillating', 'BharatMotors', '55W high-speed oscillating motor + base + safety mesh', 0, '8501', 6, 4, 'Complete motor, stand, and protective grill for table fan', 0.00, 680.00, 30.0000, 'RAW_MATERIAL', TRUE, '2026-11-29 09:30:22.723985', '2026-11-29 09:50:04.317435'),
(15, 'RM-015', 'Aerodynamic Fan Blade & Hardware Set', 'Fan', 'Powder-Coated Set', 'BharatMotors', 'Balanced aluminum/ABS blades + canopy & fasteners', 0, '8414', 6, 4, 'Blade set and mounting hardware for ceiling/table fans', 0.00, 260.00, 60.0000, 'RAW_MATERIAL', TRUE, '2026-11-29 09:30:22.725956', '2026-11-29 09:50:04.317435'),
(16, 'RM-016', 'Pure Copper Induction Heating Coil', 'Induction Cooktop', 'Multi-Strand Copper', 'BharatMotors', 'High-frequency copper heating coil with ferrite core', 0, '8516', 6, 4, 'Electromagnetic heating coil for induction cooktops', 0.00, 410.00, 40.0000, 'RAW_MATERIAL', TRUE, '2026-11-29 09:30:22.727839', '2026-11-29 09:50:04.317435'),
(17, 'RM-017', 'Induction IGBT Power & Control PCB', 'Induction Cooktop', '20A Digital Touch', 'LuminaSemi', '20A IGBT driver, LED display, cooling fan, auto-shutoff', 0, '8537', 6, 4, 'Main power and digital control PCB for induction cooktop', 0.00, 540.00, 40.0000, 'RAW_MATERIAL', TRUE, '2026-11-29 09:30:22.731016', '2026-11-29 09:50:04.317435'),
(18, 'RM-018', 'Micro-Crystal Ceramic Glass Top & Body', 'Induction Cooktop', 'Black Crystal Plate', 'ThermoGlass', 'Heat-shock resistant ceramic glass + FR-ABS base', 0, '8516', 6, 4, 'Top crystal glass surface and outer enclosure', 0.00, 340.00, 40.0000, 'RAW_MATERIAL', TRUE, '2026-11-29 09:30:22.732921', '2026-11-29 09:50:04.317435'),
(19, 'RM-019', 'Universal 6A/10A Brass Socket Module', 'Extension Board', 'Brass Contacts', 'SafeVolt', 'Child-safety shutter + heavy brass terminal socket', 0, '8536', 6, 4, 'Individual socket unit used in 3-socket & 5-socket boards', 0.00, 28.00, 200.0000, 'RAW_MATERIAL', TRUE, '2026-11-29 09:30:22.734955', '2026-11-29 09:50:04.317435'),
(20, 'RM-020', '16A Heavy Duty Power Socket & Switch', 'Extension Board', '16A 3500W Rated', 'SafeVolt', '16A ceramic-base heavy duty socket + indicator switch', 0, '8536', 6, 4, 'Heavy-duty power socket for geyser/AC/microwave extension', 0.00, 95.00, 80.0000, 'RAW_MATERIAL', TRUE, '2026-11-29 09:30:22.736754', '2026-11-29 09:50:04.317435'),
(21, 'RM-021', '3-Core ISI Heavy Power Cable', 'Extension Board', '1.5 sqmm 3-Core', 'SafeVolt', 'ISI marked PVC insulated 3-core copper power cord', 0, '8544', 6, 5, 'Heavy power cable measured in meters for extension boards', 0.00, 42.00, 150.0000, 'RAW_MATERIAL', TRUE, '2026-11-29 09:30:22.738536', '2026-11-29 09:50:04.317435'),
(22, 'RM-022', 'Flame-Retardant ABS Extension Casing', 'Extension Board', '750C FR-ABS', 'SafeVolt', 'Shock-proof FR-ABS body + 3-pin plug + fuse holder', 0, '8536', 6, 4, 'Outer housing and plug assembly for extension boards', 0.00, 75.00, 100.0000, 'RAW_MATERIAL', TRUE, '2026-11-29 09:30:22.740301', '2026-11-29 09:50:04.317435');

-- ----------------------------------------------------------------------------
-- 5. Finished Products (17 items)
-- ----------------------------------------------------------------------------
INSERT INTO products (id, product_code, name, product_family, variant_name, brand, specifications, warranty_months, hsn_code, category_id, unit_id, description, selling_price, cost_price, minimum_stock, product_type, active, created_at, updated_at) VALUES
(23, 'SKU-001', 'LED Bulb 0.5W', 'LED Bulb', '0.5W', 'VoltCraft Electronics', '0.5W Night Lamp, B22 Base, Warm/Cool Glow, Ultra-Low Power', 12, '8539', 1, 4, 'Compact 0.5W LED night bulb for bedrooms & corridors', 59.00, 28.00, 60.0000, 'FINISHED_GOOD', TRUE, '2026-11-29 09:30:22.743135', '2026-11-29 09:50:04.296967'),
(24, 'SKU-002', 'LED Bulb 9W', 'LED Bulb', '9W', 'VoltCraft Electronics', '9W, 900 lm, 6500K Cool Daylight, B22 Base, 4kV Surge', 12, '8539', 1, 4, 'Everyday 9W energy-saving LED bulb', 119.00, 58.00, 60.0000, 'FINISHED_GOOD', TRUE, '2026-11-29 09:30:22.745588', '2026-11-29 09:50:04.296967'),
(25, 'SKU-003', 'LED Bulb 12W', 'LED Bulb', '12W', 'VoltCraft Electronics', '12W, 1200 lm, 6500K Cool White, High PF > 0.95', 18, '8539', 1, 4, 'Bright 12W LED bulb for living rooms and offices', 159.00, 74.00, 50.0000, 'FINISHED_GOOD', TRUE, '2026-11-29 09:30:22.748042', '2026-11-29 09:50:04.296967'),
(26, 'SKU-004', 'LED Bulb 15W', 'LED Bulb', '15W', 'VoltCraft Electronics', '15W, 1500 lm, Wide 240 deg Beam, B22 Base', 24, '8539', 1, 4, 'High-lumen 15W LED bulb for halls and commercial spaces', 219.00, 96.00, 40.0000, 'FINISHED_GOOD', TRUE, '2026-11-29 09:30:22.750242', '2026-11-29 09:50:04.296967'),
(27, 'SKU-005', 'Smart LED TV 32 Inch', 'TV', '32 inch', 'VoltCraft Electronics', '32" HD Ready IPS, Android TV, 2x HDMI, 20W Stereo', 24, '8528', 2, 4, '32-inch compact Smart LED Television', 13999.00, 9100.00, 8.0000, 'FINISHED_GOOD', TRUE, '2026-11-29 09:30:22.752069', '2026-11-29 09:50:04.296967'),
(28, 'SKU-006', 'Smart LED TV 43 Inch', 'TV', '43 inch', 'VoltCraft Electronics', '43" 4K UHD IPS, Android TV, 3x HDMI, Dolby Audio', 24, '8528', 2, 4, '43-inch frameless 4K Smart LED Television', 22999.00, 13400.00, 6.0000, 'FINISHED_GOOD', TRUE, '2026-11-29 09:30:22.753958', '2026-11-29 09:50:04.296967'),
(29, 'SKU-007', 'Smart LED TV 50 Inch', 'TV', '50 inch', 'VoltCraft Electronics', '50" 4K HDR10 VA Panel, Dual-Band WiFi, Voice Remote', 24, '8528', 2, 4, '50-inch bezel-less 4K HDR10 Smart Television', 29999.00, 17100.00, 5.0000, 'FINISHED_GOOD', TRUE, '2026-11-29 09:30:22.755547', '2026-11-29 09:50:04.296967'),
(30, 'SKU-008', 'Smart LED TV 55 Inch', 'TV', '55 inch', 'VoltCraft Electronics', '55" 4K QLED Dolby Vision, Android TV, 24W Audio', 36, '8528', 2, 4, '55-inch flagship 4K QLED Smart Television', 38999.00, 21800.00, 4.0000, 'FINISHED_GOOD', TRUE, '2026-11-29 09:30:22.757119', '2026-11-29 09:50:04.296967'),
(31, 'SKU-009', 'Ceiling Fan 1200mm', 'Fan', 'Ceiling Fan', 'VoltCraft Electronics', '1200mm Sweep, 75W 100% Copper Motor, 380 RPM', 24, '8414', 3, 4, 'High-air-delivery AC copper ceiling fan', 1899.00, 960.00, 20.0000, 'FINISHED_GOOD', TRUE, '2026-11-29 09:30:22.759473', '2026-11-29 09:50:04.296967'),
(32, 'SKU-010', 'BLDC Ceiling Fan 1200mm', 'Fan', 'BLDC Ceiling Fan', 'VoltCraft Electronics', '28W 5-Star BLDC Motor, RF Remote, 65% Power Saving', 36, '8414', 3, 4, 'Energy-saving brushless DC ceiling fan with remote', 3299.00, 1620.00, 15.0000, 'FINISHED_GOOD', TRUE, '2026-11-29 09:30:22.761504', '2026-11-29 09:50:04.296967'),
(33, 'SKU-011', 'High-Speed Table Fan 400mm', 'Fan', 'Table Fan', 'VoltCraft Electronics', '400mm Sweep, 55W Oscillating Motor, 3-Speed Control', 24, '8414', 3, 4, 'Portable high-speed oscillating table fan', 1649.00, 980.00, 15.0000, 'FINISHED_GOOD', TRUE, '2026-11-29 09:30:22.764360', '2026-11-29 09:50:04.296967'),
(34, 'SKU-012', 'Induction Cooktop 1800W', 'Induction Cooktop', '1800W', 'VoltCraft Electronics', '1800W, 7 Indian Preset Menus, Digital Timer, Auto Shutoff', 12, '8516', 4, 4, 'Compact 1800W digital induction cooktop', 2299.00, 1340.00, 15.0000, 'FINISHED_GOOD', TRUE, '2026-11-29 09:30:22.766364', '2026-11-29 09:50:04.296967'),
(35, 'SKU-013', 'Induction Cooktop 2000W', 'Induction Cooktop', '2000W', 'VoltCraft Electronics', '2000W, Feather-Touch Glass, 8 Presets, Voltage Protection', 18, '8516', 4, 4, 'Fast-heating 2000W touch induction cooktop', 2799.00, 1460.00, 12.0000, 'FINISHED_GOOD', TRUE, '2026-11-29 09:30:22.768259', '2026-11-29 09:50:04.296967'),
(36, 'SKU-014', 'Induction Cooktop 2200W', 'Induction Cooktop', '2200W', 'VoltCraft Electronics', '2200W Pro Heavy-Duty, Dual Heat Sensor, Full Crystal Top', 24, '8516', 4, 4, 'High-power 2200W chef-grade induction cooktop', 3399.00, 1620.00, 10.0000, 'FINISHED_GOOD', TRUE, '2026-11-29 09:30:22.770047', '2026-11-29 09:50:04.296967'),
(37, 'SKU-015', 'Extension Board Round 3 Socket', 'Extension Board', 'Round 3 Socket', 'VoltCraft Electronics', '3 Universal Sockets, 3m Cable, Master Switch & Fuse', 12, '8536', 5, 4, 'Compact round 3-socket extension cord reel', 449.00, 275.00, 30.0000, 'FINISHED_GOOD', TRUE, '2026-11-29 09:30:22.771854', '2026-11-29 09:50:04.296967'),
(38, 'SKU-016', 'Extension Board Rectangular 5 Socket', 'Extension Board', 'Rectangular 5 Socket', 'VoltCraft Electronics', '5 Universal Sockets, Individual Switches, 2m ISI Cable', 12, '8536', 5, 4, '5-socket rectangular surge-protected power strip', 649.00, 340.00, 25.0000, 'FINISHED_GOOD', TRUE, '2026-11-29 09:30:22.773504', '2026-11-29 09:50:04.296967'),
(39, 'SKU-017', 'Extension Board 1 Socket Heavy Duty', 'Extension Board', '1 Socket Heavy Duty', 'VoltCraft Electronics', '16A 3500W Heavy Duty Socket, 3m Thick Cable, AC/Geyser Rated', 18, '8536', 5, 4, 'Heavy-duty 16A single-socket extension board for high-load appliances', 549.00, 310.00, 20.0000, 'FINISHED_GOOD', TRUE, '2026-11-29 09:30:22.776263', '2026-11-29 09:50:04.296967');

-- ----------------------------------------------------------------------------
-- 6. Active Bills of Materials (17 BOMs, 65 BOM items)
-- ----------------------------------------------------------------------------
INSERT INTO boms (id, finished_product_id, bom_code, version, description, status, created_at, updated_at) VALUES
(1, 23, 'BOM-001', 1, 'Standard manufacturing BOM for LED Bulb 0.5W', 'ACTIVE', '2026-11-29 09:30:22.778515', '2026-11-29 09:50:04.333165'),
(2, 24, 'BOM-002', 1, 'Standard manufacturing BOM for LED Bulb 9W', 'ACTIVE', '2026-11-29 09:30:22.778515', '2026-11-29 09:50:04.333165'),
(3, 25, 'BOM-003', 1, 'Standard manufacturing BOM for LED Bulb 12W', 'ACTIVE', '2026-11-29 09:30:22.778515', '2026-11-29 09:50:04.333165'),
(4, 26, 'BOM-004', 1, 'Standard manufacturing BOM for LED Bulb 15W', 'ACTIVE', '2026-11-29 09:30:22.778515', '2026-11-29 09:50:04.333165'),
(5, 27, 'BOM-005', 1, 'Standard manufacturing BOM for Smart LED TV 32 Inch', 'ACTIVE', '2026-11-29 09:30:22.778515', '2026-11-29 09:50:04.333165'),
(6, 28, 'BOM-006', 1, 'Standard manufacturing BOM for Smart LED TV 43 Inch', 'ACTIVE', '2026-11-29 09:30:22.778515', '2026-11-29 09:50:04.333165'),
(7, 29, 'BOM-007', 1, 'Standard manufacturing BOM for Smart LED TV 50 Inch', 'ACTIVE', '2026-11-29 09:30:22.778515', '2026-11-29 09:50:04.333165'),
(8, 30, 'BOM-008', 1, 'Standard manufacturing BOM for Smart LED TV 55 Inch', 'ACTIVE', '2026-11-29 09:30:22.778515', '2026-11-29 09:50:04.333165'),
(9, 31, 'BOM-009', 1, 'Standard manufacturing BOM for Ceiling Fan 1200mm', 'ACTIVE', '2026-11-29 09:30:22.778515', '2026-11-29 09:50:04.333165'),
(10, 32, 'BOM-010', 1, 'Standard manufacturing BOM for BLDC Ceiling Fan 1200mm', 'ACTIVE', '2026-11-29 09:30:22.778515', '2026-11-29 09:50:04.333165'),
(11, 33, 'BOM-011', 1, 'Standard manufacturing BOM for High-Speed Table Fan 400mm', 'ACTIVE', '2026-11-29 09:30:22.778515', '2026-11-29 09:50:04.333165'),
(12, 34, 'BOM-012', 1, 'Standard manufacturing BOM for Induction Cooktop 1800W', 'ACTIVE', '2026-11-29 09:30:22.778515', '2026-11-29 09:50:04.333165'),
(13, 35, 'BOM-013', 1, 'Standard manufacturing BOM for Induction Cooktop 2000W', 'ACTIVE', '2026-11-29 09:30:22.778515', '2026-11-29 09:50:04.333165'),
(14, 36, 'BOM-014', 1, 'Standard manufacturing BOM for Induction Cooktop 2200W', 'ACTIVE', '2026-11-29 09:30:22.778515', '2026-11-29 09:50:04.333165'),
(15, 37, 'BOM-015', 1, 'Standard manufacturing BOM for Extension Board Round 3 Socket', 'ACTIVE', '2026-11-29 09:30:22.778515', '2026-11-29 09:50:04.333165'),
(16, 38, 'BOM-016', 1, 'Standard manufacturing BOM for Extension Board Rectangular 5 Socket', 'ACTIVE', '2026-11-29 09:30:22.778515', '2026-11-29 09:50:04.333165'),
(17, 39, 'BOM-017', 1, 'Standard manufacturing BOM for Extension Board 1 Socket Heavy Duty', 'ACTIVE', '2026-11-29 09:30:22.778515', '2026-11-29 09:50:04.333165');

INSERT INTO bom_items (id, bom_id, raw_material_id, required_quantity, unit_id, wastage_percentage) VALUES
(1, 1, 1, 1.0000, 4, 0.00),
(2, 1, 5, 0.5000, 5, 0.00),
(3, 1, 3, 1.0000, 4, 0.00),
(4, 1, 4, 1.0000, 4, 0.00),
(5, 2, 2, 1.0000, 4, 0.00),
(6, 4, 2, 1.0000, 4, 0.00),
(7, 3, 2, 1.0000, 4, 0.00),
(8, 2, 5, 0.5000, 5, 0.00),
(9, 4, 5, 0.5000, 5, 0.00),
(10, 3, 5, 0.5000, 5, 0.00),
(11, 2, 3, 1.0000, 4, 0.00),
(12, 4, 3, 1.0000, 4, 0.00),
(13, 3, 3, 1.0000, 4, 0.00),
(14, 2, 4, 1.0000, 4, 0.00),
(15, 4, 4, 1.0000, 4, 0.00),
(16, 3, 4, 1.0000, 4, 0.00),
(17, 5, 6, 1.0000, 4, 0.00),
(18, 6, 7, 1.0000, 4, 0.00),
(19, 7, 8, 1.0000, 4, 0.00),
(20, 8, 9, 1.0000, 4, 0.00),
(21, 8, 10, 1.0000, 4, 0.00),
(22, 7, 10, 1.0000, 4, 0.00),
(23, 6, 10, 1.0000, 4, 0.00),
(24, 5, 10, 1.0000, 4, 0.00),
(25, 8, 11, 1.0000, 4, 0.00),
(26, 7, 11, 1.0000, 4, 0.00),
(27, 6, 11, 1.0000, 4, 0.00),
(28, 5, 11, 1.0000, 4, 0.00),
(29, 8, 5, 1.5000, 5, 0.00),
(30, 7, 5, 1.5000, 5, 0.00),
(31, 6, 5, 1.5000, 5, 0.00),
(32, 5, 5, 1.5000, 5, 0.00),
(33, 9, 12, 1.0000, 4, 0.00),
(34, 9, 15, 1.0000, 4, 0.00),
(35, 9, 5, 1.0000, 5, 0.00),
(36, 10, 13, 1.0000, 4, 0.00),
(37, 10, 15, 1.0000, 4, 0.00),
(38, 10, 5, 1.0000, 5, 0.00),
(39, 11, 14, 1.0000, 4, 0.00),
(40, 11, 15, 1.0000, 4, 0.00),
(41, 11, 5, 1.5000, 5, 0.00),
(42, 14, 16, 1.0000, 4, 0.00),
(43, 13, 16, 1.0000, 4, 0.00),
(44, 12, 16, 1.0000, 4, 0.00),
(45, 14, 17, 1.0000, 4, 0.00),
(46, 13, 17, 1.0000, 4, 0.00),
(47, 12, 17, 1.0000, 4, 0.00),
(48, 14, 18, 1.0000, 4, 0.00),
(49, 13, 18, 1.0000, 4, 0.00),
(50, 12, 18, 1.0000, 4, 0.00),
(51, 14, 21, 1.5000, 5, 0.00),
(52, 13, 21, 1.5000, 5, 0.00),
(53, 12, 21, 1.5000, 5, 0.00),
(54, 15, 19, 3.0000, 4, 0.00),
(55, 15, 21, 3.0000, 5, 0.00),
(56, 15, 22, 1.0000, 4, 0.00),
(57, 15, 5, 0.5000, 5, 0.00),
(58, 16, 19, 5.0000, 4, 0.00),
(59, 16, 21, 2.0000, 5, 0.00),
(60, 16, 22, 1.0000, 4, 0.00),
(61, 16, 5, 0.8000, 5, 0.00),
(62, 17, 20, 1.0000, 4, 0.00),
(63, 17, 21, 3.0000, 5, 0.00),
(64, 17, 22, 1.0000, 4, 0.00),
(65, 17, 5, 0.5000, 5, 0.00);

-- ----------------------------------------------------------------------------
-- 7. Suppliers (5 suppliers)
-- ----------------------------------------------------------------------------
INSERT INTO suppliers (id, supplier_code, name, contact_person, phone, email, address, gst_number, active, created_at, updated_at) VALUES
(1, 'S-001', 'Lumina Semiconductors Pvt Ltd', 'Rajesh Menon', '+91-9811100001', 'orders@luminasemi.example', 'Bhosari MIDC, Pune, Maharashtra', '27AABCL1001A1Z5', TRUE, '2026-11-29 09:30:22.672874', '2026-11-29 09:50:04.271468'),
(2, 'S-002', 'OptiView Display Panels India', 'Meera Krishnan', '+91-9811100002', 'supply@optiview.example', 'Ranjangaon MIDC, Pune, Maharashtra', '27AABCO2002B1Z2', TRUE, '2026-11-29 09:30:22.672874', '2026-11-29 09:50:04.271468'),
(3, 'S-003', 'Bharat Copper Motors & Coils', 'Sandeep Agarwal', '+91-9811100003', 'sales@bharatmotors.example', 'Thane Industrial Estate, Mumbai, Maharashtra', '27AABCB3003C1Z8', TRUE, '2026-11-29 09:30:22.672874', '2026-11-29 09:50:04.271468'),
(4, 'S-004', 'ThermoGlass & Appliance Parts', 'Deepak Shah', '+91-9811100004', 'procurement@thermoglass.example', 'GIDC Vatva, Ahmedabad, Gujarat', '24AABCT4004D1Z4', TRUE, '2026-11-29 09:30:22.672874', '2026-11-29 09:50:04.271468'),
(5, 'S-005', 'SafeVolt Cables & Electricals', 'Nitin Sawant', '+91-9811100005', 'dispatch@safevolt.example', 'Andheri MIDC, Mumbai, Maharashtra', '27AABCS5005E1Z1', TRUE, '2026-11-29 09:30:22.672874', '2026-11-29 09:50:04.271468');

-- ----------------------------------------------------------------------------
-- 8. Customers (2 customers)
-- ----------------------------------------------------------------------------
INSERT INTO customers (id, customer_code, name, contact_person, phone, email, address, gst_number, active, created_at, updated_at) VALUES
(1, 'C-001', 'Deccan ElectroMart Retail Pvt Ltd', 'Amit Gokhale', '+91-9822200001', 'buying@deccanelectromart.example', 'FC Road, Shivajinagar, Pune, Maharashtra', '27AABCD6001F1Z9', TRUE, '2026-11-29 09:30:22.683040', '2026-11-29 09:50:04.254151'),
(2, 'C-002', 'Western Home Appliances Distributors', 'Ritu Malhotra', '+91-9822200002', 'orders@westernappliances.example', 'Lower Parel, Mumbai, Maharashtra', '27AABCW7002G1Z3', TRUE, '2026-11-29 09:30:22.683040', '2026-11-29 09:50:04.254151');

-- ----------------------------------------------------------------------------
-- 9. Default Opening Stock (Warehouse WH-01: 22 Raw Materials + 17 Finished Goods)
-- ----------------------------------------------------------------------------
INSERT INTO inventories (id, product_id, warehouse_id, quantity_on_hand, reserved_quantity, available_quantity, updated_at, version) VALUES
-- Raw Materials (RM-001 to RM-022)
(1,  1,  1, 400.0000, 0.0000, 400.0000, CURRENT_TIMESTAMP, 0),
(2,  2,  1, 500.0000, 0.0000, 500.0000, CURRENT_TIMESTAMP, 0),
(3,  3,  1, 600.0000, 0.0000, 600.0000, CURRENT_TIMESTAMP, 0),
(4,  4,  1, 600.0000, 0.0000, 600.0000, CURRENT_TIMESTAMP, 0),
(5,  5,  1, 300.0000, 0.0000, 300.0000, CURRENT_TIMESTAMP, 0),
(6,  6,  1, 40.0000,  0.0000, 40.0000,  CURRENT_TIMESTAMP, 0),
(7,  7,  1, 35.0000,  0.0000, 35.0000,  CURRENT_TIMESTAMP, 0),
(8,  8,  1, 30.0000,  0.0000, 30.0000,  CURRENT_TIMESTAMP, 0),
(9,  9,  1, 25.0000,  0.0000, 25.0000,  CURRENT_TIMESTAMP, 0),
(10, 10, 1, 100.0000, 0.0000, 100.0000, CURRENT_TIMESTAMP, 0),
(11, 11, 1, 100.0000, 0.0000, 100.0000, CURRENT_TIMESTAMP, 0),
(12, 12, 1, 100.0000, 0.0000, 100.0000, CURRENT_TIMESTAMP, 0),
(13, 13, 1, 90.0000,  0.0000, 90.0000,  CURRENT_TIMESTAMP, 0),
(14, 14, 1, 80.0000,  0.0000, 80.0000,  CURRENT_TIMESTAMP, 0),
(15, 15, 1, 180.0000, 0.0000, 180.0000, CURRENT_TIMESTAMP, 0),
(16, 16, 1, 120.0000, 0.0000, 120.0000, CURRENT_TIMESTAMP, 0),
(17, 17, 1, 120.0000, 0.0000, 120.0000, CURRENT_TIMESTAMP, 0),
(18, 18, 1, 120.0000, 0.0000, 120.0000, CURRENT_TIMESTAMP, 0),
(19, 19, 1, 500.0000, 0.0000, 500.0000, CURRENT_TIMESTAMP, 0),
(20, 20, 1, 200.0000, 0.0000, 200.0000, CURRENT_TIMESTAMP, 0),
(21, 21, 1, 400.0000, 0.0000, 400.0000, CURRENT_TIMESTAMP, 0),
(22, 22, 1, 250.0000, 0.0000, 250.0000, CURRENT_TIMESTAMP, 0),
-- Finished Goods (SKU-001 to SKU-017)
(23, 23, 1, 150.0000, 0.0000, 150.0000, CURRENT_TIMESTAMP, 0),
(24, 24, 1, 150.0000, 0.0000, 150.0000, CURRENT_TIMESTAMP, 0),
(25, 25, 1, 120.0000, 0.0000, 120.0000, CURRENT_TIMESTAMP, 0),
(26, 26, 1, 100.0000, 0.0000, 100.0000, CURRENT_TIMESTAMP, 0),
(27, 27, 1, 20.0000,  0.0000, 20.0000,  CURRENT_TIMESTAMP, 0),
(28, 28, 1, 15.0000,  0.0000, 15.0000,  CURRENT_TIMESTAMP, 0),
(29, 29, 1, 12.0000,  0.0000, 12.0000,  CURRENT_TIMESTAMP, 0),
(30, 30, 1, 10.0000,  0.0000, 10.0000,  CURRENT_TIMESTAMP, 0),
(31, 31, 1, 50.0000,  0.0000, 50.0000,  CURRENT_TIMESTAMP, 0),
(32, 32, 1, 40.0000,  0.0000, 40.0000,  CURRENT_TIMESTAMP, 0),
(33, 33, 1, 35.0000,  0.0000, 35.0000,  CURRENT_TIMESTAMP, 0),
(34, 34, 1, 40.0000,  0.0000, 40.0000,  CURRENT_TIMESTAMP, 0),
(35, 35, 1, 35.0000,  0.0000, 35.0000,  CURRENT_TIMESTAMP, 0),
(36, 36, 1, 30.0000,  0.0000, 30.0000,  CURRENT_TIMESTAMP, 0),
(37, 37, 1, 80.0000,  0.0000, 80.0000,  CURRENT_TIMESTAMP, 0),
(38, 38, 1, 70.0000,  0.0000, 70.0000,  CURRENT_TIMESTAMP, 0),
(39, 39, 1, 50.0000,  0.0000, 50.0000,  CURRENT_TIMESTAMP, 0);

-- Matching Opening Stock Ledger Entries
INSERT INTO stock_transactions (
  transaction_number, product_id, warehouse_id, transaction_type,
  quantity, previous_stock, updated_stock, reference_type,
  reference_id, remarks, created_by, created_at
)
SELECT
  CONCAT('STK-OPEN-', LPAD(i.product_id::text, 3, '0')),
  i.product_id,
  i.warehouse_id,
  'STOCK_ADJUSTMENT',
  i.quantity_on_hand,
  0.0000,
  i.quantity_on_hand,
  'STOCK_ADJUSTMENT',
  i.id,
  'Default opening stock',
  1,
  CURRENT_TIMESTAMP
FROM inventories i
ORDER BY i.id;

-- ----------------------------------------------------------------------------
-- 10. Sync PostgreSQL Identity Sequences After Explicit ID Seeding
-- ----------------------------------------------------------------------------
SELECT setval(pg_get_serial_sequence('roles', 'id'), COALESCE((SELECT MAX(id) FROM roles), 1), TRUE);
SELECT setval(pg_get_serial_sequence('users', 'id'), COALESCE((SELECT MAX(id) FROM users), 1), TRUE);
SELECT setval(pg_get_serial_sequence('categories', 'id'), COALESCE((SELECT MAX(id) FROM categories), 1), TRUE);
SELECT setval(pg_get_serial_sequence('units', 'id'), COALESCE((SELECT MAX(id) FROM units), 1), TRUE);
SELECT setval(pg_get_serial_sequence('warehouses', 'id'), COALESCE((SELECT MAX(id) FROM warehouses), 1), TRUE);
SELECT setval(pg_get_serial_sequence('products', 'id'), COALESCE((SELECT MAX(id) FROM products), 1), TRUE);
SELECT setval(pg_get_serial_sequence('boms', 'id'), COALESCE((SELECT MAX(id) FROM boms), 1), TRUE);
SELECT setval(pg_get_serial_sequence('bom_items', 'id'), COALESCE((SELECT MAX(id) FROM bom_items), 1), TRUE);
SELECT setval(pg_get_serial_sequence('suppliers', 'id'), COALESCE((SELECT MAX(id) FROM suppliers), 1), TRUE);
SELECT setval(pg_get_serial_sequence('customers', 'id'), COALESCE((SELECT MAX(id) FROM customers), 1), TRUE);
SELECT setval(pg_get_serial_sequence('inventories', 'id'), COALESCE((SELECT MAX(id) FROM inventories), 1), TRUE);
SELECT setval(pg_get_serial_sequence('stock_transactions', 'id'), COALESCE((SELECT MAX(id) FROM stock_transactions), 1), TRUE);

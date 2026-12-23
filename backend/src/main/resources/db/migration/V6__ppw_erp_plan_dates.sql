-- Order-entry dates from the ERP, shown where the planning column of the same name is empty.
ALTER TABLE ppw_order
    ADD COLUMN erp_packaging_docs DATE, -- 包装资料(ERP下单)
    ADD COLUMN erp_bare_lamp_bom  DATE; -- 裸灯BOM(ERP下单)

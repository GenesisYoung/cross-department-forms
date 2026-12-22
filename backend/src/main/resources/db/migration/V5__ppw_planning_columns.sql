-- The columns of the PMC workbook that the ERP does not have. Plain text, because the workbook mixes dates and remarks.
ALTER TABLE ppw_order
    ADD COLUMN line_group              VARCHAR(255), -- 线组
    ADD COLUMN processing_cycle        VARCHAR(255), -- 加工周期
    ADD COLUMN sales_plan              VARCHAR(255), -- 业务计划
    ADD COLUMN pre_plan                VARCHAR(255), -- 前置计划(拉料)
    ADD COLUMN kitting_required        VARCHAR(255), -- 要求齐套日
    ADD COLUMN kitting_promised        VARCHAR(255), -- 承诺齐套日
    ADD COLUMN notes                   VARCHAR(255), -- 备注
    ADD COLUMN follow_up1              VARCHAR(255), -- three follow-up columns, one per person in the workbook
    ADD COLUMN follow_up2              VARCHAR(255),
    ADD COLUMN follow_up3              VARCHAR(255),
    ADD COLUMN test_history            VARCHAR(255), -- 新品/测试履历
    ADD COLUMN drawings                VARCHAR(255), -- 图纸
    ADD COLUMN packaging_docs          VARCHAR(255), -- 包装资料(ERP下单)
    ADD COLUMN packaging_purchase      VARCHAR(255), -- 包材(采购)
    ADD COLUMN bare_lamp_bom           VARCHAR(255), -- 裸灯BOM(ERP下单)
    ADD COLUMN bare_lamp_purchase      VARCHAR(255), -- 裸灯(采购)
    ADD COLUMN special_reminder        VARCHAR(255); -- 特别提醒

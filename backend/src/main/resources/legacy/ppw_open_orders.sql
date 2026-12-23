/* Old ERP (VEPRO, SQL Server 2008+): open customer order lines with their production progress.
   READ-ONLY. The one parameter is the earliest order date.

   Confirmed on real data (Nov and Dec 2026, docs/ppw-erp-check.sql):
   - ORDCORD2.MASTERI = ORDCORD1.ERI, and CLOSETYPE 0 = open.
   - BOMWORK.ORDERI = ORDCORD2.ERI. Matching on product and date alone also picks up other orders' production.
   - BOMWORK.INQTY is the received quantity. COMQTY is never filled, and most finished production orders stay
     CLOSETYPE 0, so the close flag alone does not show that production is finished.
   - A production order can be smaller than the order line, so its own quantity decides whether it is done.
   - CPROD is filled on few lines (about 6%); REFNO is never filled.
   - PLANORDER1 (purchase plans) holds the bare lamp plan under the order number itself, and the packaging plan under
     the number with -A in place of the week: 26093-W31 and 26093-A. INDATETIME is when it was entered. Compared with
     the PMC workbook from August 2026 on, about 9 in 10 dates are identical (docs/ppw-erp-order-dates-check.sql).
   - A split order such as 26262-1-W46 may share the packaging plan of the whole order, 26262-A. */
SELECT
    RTRIM(l.ERI)                                                      AS source_key,
    RTRIM(h.CODE)                                                     AS order_no,
    h.SDATE                                                           AS order_date,
    RTRIM(COALESCE(NULLIF(c.ABBR, ''), NULLIF(c.CNAME, ''), h.CUST))  AS customer,
    RTRIM(l.CPROD)                                                    AS customer_item,
    RTRIM(l.PROD)                                                     AS product_code,
    RTRIM(ISNULL(p.CNAME, '')) + ' ' + RTRIM(ISNULL(NULLIF(l.SPEC, ''), ISNULL(p.SPEC, ''))) AS description,
    RTRIM(COALESCE(s.CNAME, h.STAFF))                                 AS salesperson,
    l.QTY                                                             AS quantity,
    COALESCE(l.DLVDATE, h.DLVDATE)                                    AS due_date,
    w.produced_qty,
    w.work_orders,
    w.open_work_orders,
    COALESCE(pa.entered_at, pb.entered_at)                            AS packaging_entered,
    bom.entered_at                                                    AS bare_lamp_entered
FROM ORDCORD2 l WITH (NOLOCK)
JOIN ORDCORD1 h WITH (NOLOCK) ON h.ERI = l.MASTERI
OUTER APPLY (SELECT TOP 1 x.ABBR, x.CNAME FROM CUSTOMER x WITH (NOLOCK) WHERE x.CODE = h.CUST)  c
OUTER APPLY (SELECT TOP 1 x.CNAME, x.SPEC FROM PRODUCT  x WITH (NOLOCK) WHERE x.CODE = l.PROD)  p
OUTER APPLY (SELECT TOP 1 x.CNAME         FROM STAFFER  x WITH (NOLOCK) WHERE x.CODE = h.STAFF) s
OUTER APPLY (
    -- Only production orders for the ordered product itself, not its parts
    SELECT COUNT(*) AS work_orders, SUM(ISNULL(b.INQTY, 0)) AS produced_qty,
           SUM(CASE WHEN ISNULL(b.CLOSETYPE, 0) = 0 AND ISNULL(b.INQTY, 0) < b.QTY THEN 1 ELSE 0 END) AS open_work_orders
    FROM BOMWORK b WITH (NOLOCK)
    WHERE b.ORDERI = l.ERI AND b.MPROD = l.PROD
) w
CROSS APPLY (SELECT RTRIM(h.CODE) AS code) n
LEFT JOIN (SELECT CODE, MIN(INDATETIME) AS entered_at FROM PLANORDER1 WITH (NOLOCK) GROUP BY CODE) bom
    ON bom.CODE = n.code
-- 26262-1-A: everything up to the last hyphen
LEFT JOIN (SELECT CODE, MIN(INDATETIME) AS entered_at FROM PLANORDER1 WITH (NOLOCK) GROUP BY CODE) pa
    ON pa.CODE = LEFT(n.code, LEN(n.code) - CHARINDEX('-', REVERSE(n.code))) + '-A' AND n.code LIKE '%-%'
-- 26262-A: everything up to the first hyphen
LEFT JOIN (SELECT CODE, MIN(INDATETIME) AS entered_at FROM PLANORDER1 WITH (NOLOCK) GROUP BY CODE) pb
    ON pb.CODE = LEFT(n.code, CHARINDEX('-', n.code + '-') - 1) + '-A'
WHERE ISNULL(h.CLOSETYPE, 0) = 0
  AND ISNULL(l.CLOSETYPE, 0) = 0
  AND h.CODE IS NOT NULL
  AND l.QTY > 0
  AND h.SDATE >= ?

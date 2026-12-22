/* Old ERP (VEPRO, SQL Server 2008+): open customer order lines with their production progress.
   READ-ONLY. The one parameter is the earliest order date.

   Confirmed on real data (Nov and Dec 2026, docs/ppw-erp-check.sql):
   - ORDCORD2.MASTERI = ORDCORD1.ERI, and CLOSETYPE 0 = open.
   - BOMWORK.ORDERI = ORDCORD2.ERI. Matching on product and date alone also picks up other orders' production.
   - BOMWORK.INQTY is the received quantity. COMQTY is never filled, and most finished production orders stay
     CLOSETYPE 0, so the close flag alone does not show that production is finished.
   - A production order can be smaller than the order line, so its own quantity decides whether it is done.
   - CPROD is filled on few lines (about 6%); REFNO is never filled. */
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
    w.open_work_orders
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
WHERE ISNULL(h.CLOSETYPE, 0) = 0
  AND ISNULL(l.CLOSETYPE, 0) = 0
  AND h.CODE IS NOT NULL
  AND l.QTY > 0
  AND h.SDATE >= ?

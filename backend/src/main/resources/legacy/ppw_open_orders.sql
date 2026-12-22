/* Old ERP (VEPRO, SQL Server 2008+): open customer order lines with their production progress.
   READ-ONLY. The one parameter is the earliest order date.

   Confirmed on real data (Nov 2026): ORDCORD2.MASTERI = ORDCORD1.ERI, and CLOSETYPE 0 = open.
   NOT confirmed yet: the BOMWORK link, INQTY as "production finished" quantity, and CPROD as customer item no.
   docs/ppw-erp-check.sql verifies those; adjust the marked parts here if it shows something else. */
SELECT
    RTRIM(l.ERI)                                                      AS source_key,
    RTRIM(h.CODE)                                                     AS order_no,
    h.SDATE                                                           AS order_date,
    RTRIM(COALESCE(NULLIF(c.ABBR, ''), NULLIF(c.CNAME, ''), h.CUST))  AS customer,
    RTRIM(l.CPROD)                                                    AS customer_item,   -- to verify
    RTRIM(l.PROD)                                                     AS product_code,
    RTRIM(ISNULL(p.CNAME, '')) + ' ' + RTRIM(ISNULL(NULLIF(l.SPEC, ''), ISNULL(p.SPEC, ''))) AS description,
    RTRIM(COALESCE(s.CNAME, h.STAFF))                                 AS salesperson,
    l.QTY                                                             AS quantity,
    COALESCE(l.DLVDATE, h.DLVDATE)                                    AS due_date,
    w.produced_qty,
    w.work_orders
FROM ORDCORD2 l WITH (NOLOCK)
JOIN ORDCORD1 h WITH (NOLOCK) ON h.ERI = l.MASTERI
OUTER APPLY (SELECT TOP 1 x.ABBR, x.CNAME FROM CUSTOMER x WITH (NOLOCK) WHERE x.CODE = h.CUST)  c
OUTER APPLY (SELECT TOP 1 x.CNAME, x.SPEC FROM PRODUCT  x WITH (NOLOCK) WHERE x.CODE = l.PROD)  p
OUTER APPLY (SELECT TOP 1 x.CNAME         FROM STAFFER  x WITH (NOLOCK) WHERE x.CODE = h.STAFF) s
OUTER APPLY (
    -- to verify: production orders for the ordered product itself, so packaging work orders are not counted
    SELECT COUNT(*) AS work_orders, SUM(ISNULL(b.INQTY, 0)) AS produced_qty
    FROM BOMWORK b WITH (NOLOCK)
    WHERE b.ORDERI = l.ERI AND b.MPROD = l.PROD
) w
WHERE ISNULL(h.CLOSETYPE, 0) = 0
  AND ISNULL(l.CLOSETYPE, 0) = 0
  AND h.CODE IS NOT NULL
  AND l.QTY > 0
  AND h.SDATE >= ?

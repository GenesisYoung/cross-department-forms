/* ============================================================================
   Old ERP (高格 VEPRO, SQL Server) - READ-ONLY checks for the PPW production ledger.
   Purpose: confirm how a production order (BOMWORK) links to a customer order line
   (ORDCORD2), and which field says that production is finished.
   Every statement is a SELECT with NOLOCK. Works on SQL Server 2008 and later.
   Run each block and export each result as CSV (K1.csv ... K6.csv).
   ============================================================================ */

/* K1. Production orders of the last year: which field points to the customer order line? */
SELECT
    COUNT(*)                                                       AS work_orders,
    SUM(CASE WHEN a.ERI IS NOT NULL THEN 1 ELSE 0 END)             AS orderi_is_order_line,
    SUM(CASE WHEN a2.ERI IS NOT NULL THEN 1 ELSE 0 END)            AS orderi_is_order_header,
    SUM(CASE WHEN b.ERI IS NOT NULL THEN 1 ELSE 0 END)             AS srceri_is_order_line,
    SUM(CASE WHEN c.ERI IS NOT NULL THEN 1 ELSE 0 END)             AS srceri_is_plan_line,
    SUM(CASE WHEN d.ERI IS NOT NULL THEN 1 ELSE 0 END)             AS planeri_is_plan_line,
    SUM(CASE WHEN e.ERI IS NOT NULL THEN 1 ELSE 0 END)             AS nederi_is_order_line,
    SUM(CASE WHEN f.ERI IS NOT NULL THEN 1 ELSE 0 END)             AS order_line_bomworkeri_is_this,
    SUM(CASE WHEN a.PROD = w.MPROD THEN 1 ELSE 0 END)              AS orderi_line_same_product
FROM BOMWORK w WITH (NOLOCK)
OUTER APPLY (SELECT TOP 1 x.ERI, x.PROD FROM ORDCORD2 x WITH (NOLOCK) WHERE x.ERI = w.ORDERI)     a
OUTER APPLY (SELECT TOP 1 x.ERI FROM ORDCORD1   x WITH (NOLOCK) WHERE x.ERI = w.ORDERI)           a2
OUTER APPLY (SELECT TOP 1 x.ERI FROM ORDCORD2   x WITH (NOLOCK) WHERE x.ERI = w.SRCERI)           b
OUTER APPLY (SELECT TOP 1 x.ERI FROM PLANORDER2 x WITH (NOLOCK) WHERE x.ERI = w.SRCERI)           c
OUTER APPLY (SELECT TOP 1 x.ERI FROM PLANORDER2 x WITH (NOLOCK) WHERE x.ERI = LEFT(w.PLANERI,16)) d
OUTER APPLY (SELECT TOP 1 x.ERI FROM ORDCORD2   x WITH (NOLOCK) WHERE x.ERI = w.NEDERI)           e
OUTER APPLY (SELECT TOP 1 x.ERI FROM ORDCORD2   x WITH (NOLOCK) WHERE x.BOMWORKERI = w.ERI)       f
WHERE w.SDATE >= DATEADD(year, -1, GETDATE());

/* K2. Which "finished" signs are used? Close flag against the received and completed quantities. */
SELECT x.CLOSETYPE, x.inqty_state, x.comqty_state, COUNT(*) AS work_orders,
       MIN(x.SDATE) AS oldest, MAX(x.SDATE) AS newest
FROM (
    SELECT w.CLOSETYPE, w.SDATE,
           CASE WHEN ISNULL(w.INQTY, 0) = 0 THEN 'none' WHEN w.INQTY < w.QTY THEN 'part' ELSE 'full' END   AS inqty_state,
           CASE WHEN ISNULL(w.COMQTY, 0) = 0 THEN 'none' WHEN w.COMQTY < w.QTY THEN 'part' ELSE 'full' END AS comqty_state
    FROM BOMWORK w WITH (NOLOCK)
    WHERE w.SDATE >= DATEADD(year, -1, GETDATE())
) x
GROUP BY x.CLOSETYPE, x.inqty_state, x.comqty_state
ORDER BY work_orders DESC;

/* K3. Assembly or packaging? Production orders by department, type and product class. */
SELECT TOP 60 RTRIM(w.DPTNO) AS dptno, w.WORKTYPE, RTRIM(p.CLAS) AS product_class, RTRIM(k.NAME) AS class_name,
       COUNT(*) AS work_orders, MIN(RTRIM(w.CODE)) AS example_code, MIN(RTRIM(w.MPROD)) AS example_product
FROM BOMWORK w WITH (NOLOCK)
LEFT JOIN PRODUCT  p WITH (NOLOCK) ON p.CODE = w.MPROD
LEFT JOIN PRODCLAS k WITH (NOLOCK) ON k.CODE = p.CLAS
WHERE w.SDATE >= DATEADD(year, -1, GETDATE())
GROUP BY w.DPTNO, w.WORKTYPE, p.CLAS, k.NAME
ORDER BY work_orders DESC;

/* K4. Real rows: the 60 newest customer order lines that have a production order for the same product. */
SELECT TOP 60
    RTRIM(h.CODE) AS order_no, h.SDATE AS order_date, RTRIM(l.PROD) AS product, l.QTY AS order_qty,
    h.CLOSETYPE AS order_closed, l.CLOSETYPE AS line_closed,
    RTRIM(w.CODE) AS work_order, w.SDATE AS work_date, w.QTY AS work_qty, w.INQTY, w.COMQTY, w.GOTQTY,
    w.CLOSETYPE AS work_closed, w.ENDDATE, w.CLOSETIME, RTRIM(w.DPTNO) AS dptno, w.WORKTYPE,
    CASE WHEN w.ORDERI = l.ERI THEN 1 ELSE 0 END AS linked_by_orderi,
    CASE WHEN w.SRCERI = l.ERI THEN 1 ELSE 0 END AS linked_by_srceri,
    CASE WHEN w.NEDERI = l.ERI THEN 1 ELSE 0 END AS linked_by_nederi
FROM ORDCORD2 l WITH (NOLOCK)
JOIN ORDCORD1 h WITH (NOLOCK) ON h.ERI = l.MASTERI
JOIN BOMWORK  w WITH (NOLOCK) ON w.MPROD = l.PROD AND w.SDATE >= h.SDATE
WHERE h.SDATE BETWEEN DATEADD(day, -120, GETDATE()) AND DATEADD(day, -30, GETDATE())
ORDER BY h.SDATE DESC, h.CODE, l.SERIAL, w.SDATE;

/* K5. Where is the customer's own item number (客户货号)? */
SELECT COUNT(*) AS lines,
       SUM(CASE WHEN ISNULL(l.CPROD, '')  <> '' THEN 1 ELSE 0 END) AS cprod_filled,
       SUM(CASE WHEN ISNULL(l.CPNAME, '') <> '' THEN 1 ELSE 0 END) AS cpname_filled,
       SUM(CASE WHEN ISNULL(l.REFNO, '')  <> '' THEN 1 ELSE 0 END) AS refno_filled,
       MIN(NULLIF(RTRIM(l.CPROD), '')) AS cprod_example, MIN(NULLIF(RTRIM(l.REFNO), '')) AS refno_example
FROM ORDCORD2 l WITH (NOLOCK)
WHERE l.SDATE >= DATEADD(year, -1, GETDATE());

/* K6. How many order lines would the ledger show today, and how many have a linked production order? */
SELECT COUNT(*) AS open_lines,
       SUM(CASE WHEN w.n > 0 THEN 1 ELSE 0 END)                     AS with_work_order,
       SUM(CASE WHEN w.produced >= l.QTY THEN 1 ELSE 0 END)         AS production_finished
FROM ORDCORD2 l WITH (NOLOCK)
JOIN ORDCORD1 h WITH (NOLOCK) ON h.ERI = l.MASTERI
OUTER APPLY (SELECT COUNT(*) AS n, SUM(ISNULL(b.INQTY, 0)) AS produced
             FROM BOMWORK b WITH (NOLOCK) WHERE b.ORDERI = l.ERI AND b.MPROD = l.PROD) w
WHERE ISNULL(h.CLOSETYPE, 0) = 0 AND ISNULL(l.CLOSETYPE, 0) = 0 AND l.QTY > 0
  AND h.SDATE >= DATEADD(day, -365, GETDATE());

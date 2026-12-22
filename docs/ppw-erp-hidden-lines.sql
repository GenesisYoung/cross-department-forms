/* Old ERP (VEPRO, SQL Server) - READ-ONLY.
   K7. Open order lines the PPW ledger hides although less than the ordered quantity was produced, because none of
   their production orders is still running. If a line here still needs production, the finish rule must change. */
SELECT RTRIM(h.CODE) AS order_no, h.SDATE AS order_date, RTRIM(l.PROD) AS product, l.QTY AS order_qty,
       w.work_qty, w.produced_qty, w.work_orders, w.closed_work_orders
FROM ORDCORD2 l WITH (NOLOCK)
JOIN ORDCORD1 h WITH (NOLOCK) ON h.ERI = l.MASTERI
OUTER APPLY (
    SELECT COUNT(*) AS work_orders, SUM(b.QTY) AS work_qty, SUM(ISNULL(b.INQTY, 0)) AS produced_qty,
           SUM(CASE WHEN ISNULL(b.CLOSETYPE, 0) <> 0 THEN 1 ELSE 0 END) AS closed_work_orders,
           SUM(CASE WHEN ISNULL(b.CLOSETYPE, 0) = 0 AND ISNULL(b.INQTY, 0) < b.QTY THEN 1 ELSE 0 END) AS open_work_orders
    FROM BOMWORK b WITH (NOLOCK)
    WHERE b.ORDERI = l.ERI AND b.MPROD = l.PROD
) w
WHERE ISNULL(h.CLOSETYPE, 0) = 0 AND ISNULL(l.CLOSETYPE, 0) = 0 AND h.CODE IS NOT NULL AND l.QTY > 0
  AND h.SDATE >= DATEADD(day, -365, GETDATE())
  AND w.produced_qty > 0 AND w.produced_qty < l.QTY AND w.open_work_orders = 0
ORDER BY h.SDATE DESC, h.CODE, l.SERIAL;

/* Old ERP (VEPRO, SQL Server 2008+) - READ-ONLY.
   M1. Every document whose number starts like a customer order number of the last 200 days, with all its dates.
   Purpose: find where "<order number>" and "<order number>+A" were entered, and which date is the order-entry date.
   The dates are compared with the 包装资料 and 裸灯BOM columns of the PMC workbook.
   Export the result as CSV. */
SELECT o.order_no, d.doc, RTRIM(d.CODE) AS doc_no, d.plan_type, d.SDATE AS doc_date, d.INDATETIME AS entered_at,
       d.SCRDATE AS audited_at, d.CLOSETYPE
FROM (
    SELECT RTRIM(h.CODE) AS order_no, LEFT(h.CODE, CHARINDEX('-', h.CODE + '-') - 1) AS base
    FROM ORDCORD1 h WITH (NOLOCK)
    WHERE h.SDATE >= DATEADD(day, -200, GETDATE()) AND h.CODE LIKE '[0-9][0-9][0-9][0-9][0-9]-%'
) o
JOIN (
    SELECT 'ORDCORD1' AS doc, CODE, NULL AS plan_type, SDATE, INDATETIME, SCRDATE, CLOSETYPE
    FROM ORDCORD1 WITH (NOLOCK) WHERE SDATE >= DATEADD(day, -230, GETDATE())
    UNION ALL
    SELECT 'PLANORDER1', CODE, PLANTYPE, SDATE, INDATETIME, SCRDATE, CLOSETYPE
    FROM PLANORDER1 WITH (NOLOCK) WHERE SDATE >= DATEADD(day, -230, GETDATE())
    UNION ALL
    SELECT 'MRPHIS1', CODE, NULL, SDATE, MRPDATE, NULL, NULL
    FROM MRPHIS1 WITH (NOLOCK) WHERE SDATE >= DATEADD(day, -230, GETDATE())
) d ON d.CODE LIKE o.base + '%'
ORDER BY o.order_no, d.doc, d.CODE;

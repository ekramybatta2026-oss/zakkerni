INSTALL httpfs; LOAD httpfs; INSTALL spatial; LOAD spatial; SET s3_region='us-west-2';
ATTACH 'https://stac.overturemaps.org/latest.ddb' AS o (READ_ONLY);
DESCRIBE SELECT * FROM o.place;
CREATE TABLE p AS SELECT names, basic_category bc, taxonomy, confidence, operating_status os, sources, ST_X(ST_Centroid(geometry)) x, ST_Y(ST_Centroid(geometry)) y FROM o.place WHERE bbox.xmin BETWEEN 46.2 AND 47.1 AND bbox.ymin BETWEEN 24.3 AND 25.1;
.maxrows 60
SELECT count(*) FROM p;
SELECT bc,count(*) n FROM p WHERE names.primary ILIKE '%مسجد%' OR names.primary ILIKE '%جامع%' OR names.primary ILIKE '%mosque%' OR names.primary ILIKE '%masjid%' OR bc ILIKE '%mosque%' GROUP BY 1 ORDER BY 2 DESC LIMIT 15;
CREATE TABLE m AS SELECT * FROM p WHERE bc ILIKE '%mosque%' OR taxonomy::VARCHAR ILIKE '%mosque%';
SELECT count(*), count(*) FILTER (x BETWEEN 46.50 AND 46.66 AND y BETWEEN 24.58 AND 24.70) laban FROM m;
.mode csv
SELECT 'ROW',names.primary,round(confidence,2) c,os,round(x,5) x,round(y,5) y,sources[1].dataset FROM m WHERE x BETWEEN 46.50 AND 46.66 AND y BETWEEN 24.58 AND 24.70 ORDER BY y LIMIT 160;

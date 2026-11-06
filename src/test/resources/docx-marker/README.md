# Frontend/compiler contract fixtures

Each directory contains an unchanged original DOCX, a DOCX compiled by the
frontend scanner/compiler and its FieldSchema array. Nine originals are generated
fixtures; mau01/02/03 come from the local research forms documented in the
frontend fixtures README. These files test server-side validation of explicit
markers, not backend variable inference.

Regenerate from KLTN-FE after reviewing intended golden changes:

```
npm run test:docx
npm run fixtures:docx:backend
```

The persistence suite uses H2 only. No live PostgreSQL or object storage is needed.

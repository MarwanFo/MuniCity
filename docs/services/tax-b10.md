# Majorations, relances et historique fiscal · B10 (F-17, F-18, RM-04)

Ce module étend `services/tax-service` avec le calcul des majorations de retard, les relances idempotentes, la régularisation et l’historique fiscal par contribuable.

## 1. Barème officiel RM-04 (données de test documentées)

Soit $P$ le montant principal en MAD (`principal_amount_mad`) et $m \ge 0$ le nombre de mois complets écoulés après la date d’échéance (`due_date`) :

| Situation par rapport à `due_date` | Statut avis | Majoration | Blocage autorisation commerciale |
|---|---|---|---|
| `asOfDate <= due_date` | `TO_PAY` | `0,00 MAD` | Non (`eligible = true`, `CLEAR`) |
| `due_date < asOfDate <= due_date + 12 mois` *(y compris exactement 12 mois)* | `OVERDUE` | $P \times (0{,}10 + 0{,}005 \times m)$ | Non (`eligible = true`, `CLEAR`) |
| `asOfDate > due_date + 12 mois` | `OVERDUE` | $P \times (0{,}10 + 0{,}005 \times m)$ | **Oui** (`eligible = false`, `UNPAID_TAX_NOTICE`) |
| Régularisé (`PAID`) | `PAID` | Figée au montant réglé | Non (`eligible = true`, `CLEAR`) |

Tous les calculs utilisent `BigDecimal` avec arrondi `HALF_UP` à 2 décimales.

## 2. Relances et historique (F-17, F-18)

- **Relances uniques par mois de retard** : la table `tax_reminder_event` porte la contrainte unique `(notice_id, months_overdue)` ; relancer le traitement pour un même mois ne duplique pas l’événement.
- **Historique contribuable (A15 / F-18)** : `GET /api/v1/taxpayers/{citizenId}/history` retourne l’éligibilité, les assiettes, les avis (avec majorations recalculées) et les relances.

## 3. Vérification automatisée (`RM04Test`)

```powershell
mvn -f services/tax-service/pom.xml -B -ntp clean verify
```


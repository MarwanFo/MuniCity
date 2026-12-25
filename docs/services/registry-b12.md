# Simulateur SOAP « Registre national » · B12 (F-23)

Service JAX-WS autonome exécuté dans un conteneur séparé (`services/registry-simulator/`) et consommé par `services/payment-service` pour la situation du foyer (F-23 / RM-03).

## 1. Contrat WSDL et opération

- **URL WSDL (réseau Docker)** : `http://registry-simulator:8095/ws/registry?wsdl`
- **Namespace** : `http://registry.municity.ma/`
- **Service / Port** : `NationalRegistryService` / `NationalRegistryPort`
- **Opération** : `getHouseholdSituation(householdId)` → `HouseholdSituation` (`found`, `householdId`, `category`, `annualIncomeMad`, `dependentsCount`, `exemptionEligible`).

## 2. Jeu de données fictif

| `householdId` | `found` | `category` | `exemptionEligible` |
|---|---|---|---|
| `foy-42` | `true` | `SOCIAL_AID` | `true` |
| `foy-10` | `true` | `LOW_INCOME` | `true` |
| `foy-dis` | `true` | `DISABILITY` | `true` |
| `foy-std` | `true` | `STANDARD` | `false` |
| `foy-slow` | `true` | `STANDARD` (délai `2500 ms` simulé) | `false` |
| Autre | `false` | `UNKNOWN` | `false` |

## 3. Vérification locale

```powershell
mvn -f services/registry-simulator/pom.xml -B -ntp clean verify
mvn -f services/payment-service/pom.xml -B -ntp clean verify
```


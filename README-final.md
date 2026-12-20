# HAI704I – TP5 Microservices

**Binôme :** NECHAB Safouane (22315893, IASD) – SAHNOUNE Rayane (22317959, GL)

**Dépôt Git :** https://github.com/rayanesahnoune/TP5_Microservices

Un service `onboarding` orchestre l'intégration d'un employé à travers trois services : `employee` crée la fiche, `payroll` ouvre le compte de paie et `equipment` attribue un portable. Il compense les étapes déjà faites en cas de refus (Saga), et résiste aux pannes avec des délais, des réessais et un mode dégradé.

## Prérequis

- Java 17 ou plus (`java -version`)
- Maven 3.9 ou plus (`mvn -version`)
- curl

## Services

| Service | Port | Rôle |
|---|---|---|
| `employee` | 8080 | Fiches employés (TP3, inchangé), H2 dans `donnees/` |
| `payroll` | 8081 | Comptes de paie (en mémoire) |
| `equipment` | 8082 | Attribution des portables (en mémoire) |
| `onboarding` | 8083 | Orchestrateur (notre code) |

## Compiler

Depuis la racine du projet :

```bash
mvn clean package
```

## Démarrer

Un terminal par service, depuis la racine du projet :

```bash
java -jar employee/target/employe-rest.jar
java -jar payroll/target/payroll.jar
java -jar equipment/target/equipment.jar
java -jar onboarding/target/onboarding.jar
```

Vérifier que les services répondent :

```bash
curl -i http://localhost:8080/api/v1/employes
curl -i http://localhost:8081/api/v1/payroll-accounts
curl -i http://localhost:8082/api/v1/assignments
```

## Remettre les données à zéro

À faire avant chaque test :

1. Redémarrer `payroll` et `equipment` (leurs données sont en mémoire).
2. Arrêter `employee`, supprimer sa base, puis le relancer :
   ```bash
   rm -rf donnees
   java -jar employee/target/employe-rest.jar
   ```

## Requête d'intégration

```bash
curl -i -X POST http://localhost:8083/api/v1/onboardings -H "Content-Type: application/json" -d @requests/employee.json
```

Sous Windows PowerShell, utiliser `curl.exe` et écrire `-d "@requests/employee.json"`.

Vérifier l'état après un test :

```bash
curl -i http://localhost:8080/api/v1/employes/E-2001
curl -i http://localhost:8081/api/v1/payroll-accounts
curl -i http://localhost:8082/api/v1/assignments
```

## Tests

Remettre les données à zéro avant chaque test.

| Test | Lancement | Attendu |
|---|---|---|
| Cas normal | les 4 services normalement | `201`, `COMPLETED`, `LAPTOP-1` |
| Plus de stock (Saga) | `java -jar equipment/target/equipment.jar --equipment.stock=0` | `409`, puis `404` sur l'employé et `[]` pour les comptes |
| Panne passagère | `java -jar payroll/target/payroll.jar --payroll.fail-first=2` | `201` |
| Panne longue | `java -jar payroll/target/payroll.jar --payroll.fail-first=99` | `503`, puis `404` sur l'employé et `[]` pour les comptes |
| `equipment` arrêté | arrêter `equipment` | `202`, `EQUIPMENT_PENDING`, l'employé et le compte sont gardés |
| `equipment` lent | `java -jar equipment/target/equipment.jar --equipment.delay-ms=6000` | `202` en moins de 5 s (lancer avec `time curl ...`) |

## Ce qui marche

Les six tests donnent le résultat attendu :

- **Cas normal** : `201 COMPLETED` avec `LAPTOP-1`.
- **Plus de stock** : `409`. L'employé est supprimé (`404`) et le compte fermé (`[]`).
- **Panne passagère** : `201`. Les deux premiers appels à `payroll` échouent, le troisième réussit.
- **Panne longue** : `503` en 2,34 s, soit 1,5 s d'attente entre les 3 essais. L'employé et le compte sont supprimés.
- **`equipment` arrêté** : `202 EQUIPMENT_PENDING`. L'employé et le compte sont gardés.
- **`equipment` lent** : `202` en 2,76 s. Le portable est quand même attribué par `equipment` quelques secondes plus tard.

## Ce qui ne marche pas / limites

- **Renvoyer une requête déjà commencée donne `409`.** `onboarding` tire une nouvelle clé d'idempotence à chaque requête : `employee` voit alors une nouvelle création pour un matricule existant, et la refuse. Il faut remettre les données à zéro entre deux tests.
- **Un `EQUIPMENT_PENDING` n'est pas repris automatiquement.** L'attribution du portable doit être relancée à la main.

# Séparation des responsabilités dans Donor Service

Les routes REST et les tables existantes sont conservées. Les contrôleurs lisent les paramètres HTTP et délèguent au service correspondant.

- `InstitutionAccess` retrouve l'établissement d'un compte ou d'un membre actif de son équipe. Le filtre de session et les permissions REST continuent de s'appliquer.
- `BankInventory` centralise la lecture des niveaux et les mouvements du stock. Une réservation et son événement de projection sont validés dans la même transaction locale.
- `AttendanceWorkflow` porte la validation des rendez-vous, la règle liée au jour du don et la mise à jour du stock. `BankRequestWorkflow` porte les transitions des demandes hospitalières.
- `AdminReporting` calcule les statistiques administratives agrégées. `StatsController` n'expose que la route existante.

La [projection gRPC/SOAP](remote-integration-staging.md) reste inactive par défaut. Cette séparation n'est pas une migration des données ni un transfert de la source de vérité à un autre service.

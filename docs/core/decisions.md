# A15 · Décision et délégation de signature

Tickets #35 et #36. La page `/municity/decisions` utilise le principal et les rôles du conteneur. La signature est une validation métier nominative. La génération du document relève de F-14.

## Qui peut signer ?

Le responsable actif voit les propositions de son service et de son annexe qui lui appartiennent ou restent sans titulaire. Un dossier issu de F-07 peut être signé directement par ce responsable ou rattaché explicitement à son portefeuille. Un instructeur mandaté ne voit que les dossiers du responsable qui lui délègue la signature. Une simple affectation ou proposition ne permet jamais de signer.

Le responsable indique le sujet Keycloak de l’agent et une durée entière de 1 à 30 jours. La table agent ne stocke pas les rôles. Pour prouver son rôle INSTRUCTEUR, le destinataire accepte dans sa propre session. L’invitation reste valable 24 heures et ne confère aucun accès. La durée court à partir de l’acceptation. Début inclus, fin exclue. Les deux agents doivent être actifs, distincts et du même service et de la même annexe. Une révocation retire le droit immédiatement.

La signature verrouille le dossier et contrôle à nouveau le mandat après la réponse fiscale. La décision conserve le signataire réel, le mandat éventuel et l’heure. Le journal enregistre les actions, les refus métier et les expirations. Le minuteur assure une seule trace d’expiration, même après redémarrage. Son exécution ne conditionne pas les droits. Le durcissement global du journal et l’audit de toutes les lectures relèvent de A17.

## Décision

- Une proposition F-11 est nécessaire. Le responsable peut choisir une autre issue. Refus et complément exigent un motif de 1 à 2 000 caractères après suppression des espaces de bord.
- Un complément garde le dossier actif sous EN_ATTENTE_COMPLEMENT. La reprise de l’instruction après réception des pièces doit remettre le dossier en instruction. Le test simule cette transition en base. Cette page ne reçoit pas de pièces.
- Accord et refus sont définitifs. Le propriétaire peut lire ses décisions et motifs. Une notification DecisionIssued par signature entre dans evenement_sortant dans la transaction de la décision. Aucun motif détaillé dans le message. Le relais A06 utilise MUNICITY_JMS_URL, MUNICITY_JMS_USER et MUNICITY_JMS_PASSWORD.

## Intégration fiscale

Renseigner côté catalogue `demarche.commerciale` pour chaque révision selon le référentiel approuvé. Une valeur NULL bloque tout accord. La valeur n’est jamais fournie par le formulaire de signature. Le raccordement à l’éditeur du catalogue reste à effectuer.

Configurer les variables du serveur hors Git.

| Variable | Valeur attendue |
| --- | --- |
| MUNICITY_TOKEN_URL | URL HTTPS du point de terminaison OAuth2 du realm |
| MUNICITY_CORE_CLIENT_SECRET | Secret du client technique core-service-client |
| MUNICITY_GATEWAY_URL | Origine HTTPS sans barre finale, sans préfixe /api/v1 |

HTTP sur 127.0.0.1 est réservé aux tests. Le cœur demande un jeton client_credentials puis appelle GET /api/v1/taxpayers/{citizenId}/eligibility avec X-Correlation-ID et l’UUID métier du citoyen. B10 calcule le seuil strict de plus de 12 mois. Le cœur exige une réponse cohérente, le même citoyen et un horodatage lisible. Seul le couple true et CLEAR autorise l’accord commercial. Un impayé bloquant ou un contribuable inconnu empêche l’accord sans signer un refus automatique. En cas de panne ou de réponse inexploitable, le marqueur attente_fiscale_depuis conserve le dossier actif et la réponse HTTP 503 invite à réessayer. Une nouvelle signature relance le contrôle.

## Démonstration isolée

1. Avec Java 21 et Docker, lancer `mvn -B -ntp clean verify`. DecisionIT utilise PostgreSQL 16. ControleFiscalTest simule OAuth2 et B10 via HTTP à 12 mois et à 12 mois plus un jour. Les tests ne nécessitent aucun secret réel.
2. Pour une démo manuelle sur une base jetable migrée, charger les fixtures de test `fixtures/R__guichet.sql` et `instruction/R__instruction.sql` une fois puis exécuter le SQL ci-dessous. Utiliser des comptes de test ayant les sujets chef, sara et test-a, avec respectivement les rôles RESPONSABLE_SERVICE, INSTRUCTEUR et CITOYEN. Adapter les sujets si nécessaire.

```sql
INSERT INTO agent(sub_keycloak,service_id,annexe_id,nom)
SELECT 'chef',service_id,annexe_id,'Chef' FROM agent WHERE sub_keycloak='sara';
UPDATE demarche SET commerciale=true WHERE code='ACTE';
UPDATE demande SET statut='EN_INSTRUCTION' WHERE numero='MC-1';
INSERT INTO proposition(demande_id,auteur_id,choix,motif)
SELECT d.id,a.id,'ACCORD','Dossier complet' FROM demande d CROSS JOIN agent a
WHERE d.numero='MC-1' AND a.sub_keycloak='sara';
```

3. La classification commerciale de cette fixture est fictive. Le chef invite Sara pour un jour. Après acceptation, Sara ne voit pas MC-1 avant le rattachement par le chef.
4. Sans B10, tenter un accord et constater l’attente, sans décision ni événement. Essayer un refus vide, puis un refus motivé. Vérifier le motif côté citoyen et révoquer la délégation côté chef.
5. Après fusion des branches, vérifier Keycloak A08, l’éditeur du catalogue, les dossiers réels F-07/F-11, le service fiscal B10 et la réception JMS B05. Les migrations V3, V5, V7, V9 et V15, les ressources communes du portail et le relais A06 sont repris pour permettre une vérification indépendante de develop.

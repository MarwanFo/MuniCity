# Transfert — réservation concurrente

La démonstration ci-dessous utilise la PR #54 dans un environnement de test isolé. Les identités fictives et les deux serveurs sont créés par ReservationNavigateur. Le test laisse cinq minutes pour agir. Il ne valide pas encore le realm Keycloak commun.

## Préparation sur le poste de démonstration

Installer JDK 21, Maven et Docker Desktop en mode Linux, puis utiliser un clone séparé de MuniCity. Depuis ce clone, récupérer la branche de #54 et vérifier qu’elle correspond à la PR.

```powershell
git fetch origin feature/F-06-formulaire-reservation-a05
git switch --detach origin/feature/F-06-formulaire-reservation-a05
docker build -t municity-core:a05 .
mvn "-Dit.test=RM07Test,ReservationNavigateur" verify
```

Le terminal affiche deux liens, Amal et Bilal. Les ouvrir dans deux navigateurs ou profils isolés avant de réserver. Le test charge sa propre base PostgreSQL et s'arrête automatiquement après cinq minutes.

## Scénario à reproduire ensemble

1. Vérifier que les deux pages affichent le même créneau à une place.
2. Soumettre les deux réservations presque simultanément.
3. Vérifier un succès et un conflit. Actualiser la confirmation gagnante et relever sa référence.
4. Exécuter ou consulter RM07Test pour observer le contrôle de concurrence en base. Le résultat figure dans les rapports Maven Failsafe.
5. Chaymae explique le verrouillage du créneau, la vérification des places, la contrainte unique et le rôle de la transaction. Marwan vérifie le parcours avec elle.

## Preuve à compléter après la séance

- Date, branche et commit testés : à compléter.
- Poste et versions utilisées : à compléter.
- Résultat de chaque navigateur et référence de la réservation : à compléter.
- Explication croisée et observations des deux membres : à compléter.
- Résultat CI sur la version intégrée : à compléter.

Après intégration, rejouer le scénario avec deux véritables comptes du realm partagé et vérifier les droits. Le délai RM-01 et la liste d’attente sont couverts par RM01Test dans #66 et nécessitent leur propre démonstration intégrée.

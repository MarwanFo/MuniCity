package ma.municity.service;

import jakarta.ejb.EJB;
import jakarta.ejb.Schedule;
import jakarta.ejb.Stateless;

@Stateless
public class Actualisation {
    @EJB CacheMunicipal cache;

    @Schedule(hour = "*", minute = "*", persistent = false)
    public void chaqueMinute() {
        cache.actualiser();
    }
}

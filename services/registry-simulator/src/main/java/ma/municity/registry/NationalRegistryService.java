package ma.municity.registry;

import jakarta.jws.WebMethod;
import jakarta.jws.WebParam;
import jakarta.jws.WebResult;
import jakarta.jws.WebService;
import ma.municity.registry.model.HouseholdSituation;

@WebService(
        name = "NationalRegistryPort",
        targetNamespace = "http://registry.municity.ma/"
)
public interface NationalRegistryService {

    @WebMethod(operationName = "getHouseholdSituation")
    @WebResult(name = "situation")
    HouseholdSituation getHouseholdSituation(
            @WebParam(name = "householdId") String householdId
    );
}


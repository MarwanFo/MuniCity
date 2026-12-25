package ma.municity.payment.soap;

import jakarta.jws.WebMethod;
import jakarta.jws.WebParam;
import jakarta.jws.WebResult;
import jakarta.jws.WebService;

@WebService(
        name = "NationalRegistryPort",
        targetNamespace = "http://registry.municity.ma/"
)
public interface NationalRegistryPort {

    @WebMethod(operationName = "getHouseholdSituation")
    @WebResult(name = "situation")
    HouseholdSituation getHouseholdSituation(
            @WebParam(name = "householdId") String householdId
    );
}


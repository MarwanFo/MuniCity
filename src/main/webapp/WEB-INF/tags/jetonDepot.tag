<%@ tag pageEncoding="UTF-8" body-content="empty" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<input type="hidden" name="csrf" value="<c:out value='${requestScope.csrfDepot}'/>">
<input type="hidden" name="depot" value="${requestScope.vue.depot()}">
<input type="hidden" name="version" value="${requestScope.vue.version()}">

package ma.municity.controller;

import jakarta.inject.Inject;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;
import ma.municity.filter.MesuresHttp;
import java.io.IOException;

@WebServlet("/metrics")
public class MesuresServlet extends HttpServlet {
    @Inject MesuresHttp mesures;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
        res.setContentType("text/plain; version=0.0.4; charset=UTF-8");
        res.getWriter().print(mesures.prometheus());
    }
}

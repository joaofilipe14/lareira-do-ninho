package pt.lareiradoninho.config;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class SpaFallbackController {

    @GetMapping({
            "/",
            "/login",
            "/dashboard",
            "/importar",
            "/contas",
            "/orcamentos",
            "/movimentos",
            "/despesas-fixas"
    })
    public String index() {
        return "forward:/index.html";
    }
}
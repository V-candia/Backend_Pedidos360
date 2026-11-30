package cl.duoc.pedidos360.notify;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import cl.duoc.pedidos360.common.ApiException;

/** Descarga el PDF que generó InvoiceListener. Admin/Operador ven todas; el Cliente solo las de sus pedidos. */
@RestController
@RequestMapping("/api/invoices")
public class InvoiceController {

    @GetMapping("/{orderId}")
    @PreAuthorize("hasAnyRole('Admin','Operador','Cliente')")
    ResponseEntity<ByteArrayResource> download(@PathVariable String orderId, Authentication auth) throws IOException {
        var file = InvoiceStorage.file(orderId);
        if (!file.exists() || !allowed(orderId, auth)) { // 404 también si no es suyo: no revela que existe
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Aún no se ha generado la factura de este pedido");
        }
        var body = new ByteArrayResource(Files.readAllBytes(file.toPath()));
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"factura-" + orderId + ".pdf\"")
                .body(body);
    }

    private boolean allowed(String orderId, Authentication auth) throws IOException {
        boolean staff = auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_Admin") || a.getAuthority().equals("ROLE_Operador"));
        if (staff) return true;
        var owner = InvoiceStorage.ownerFile(orderId);
        if (!owner.exists()) return false;
        return Files.readString(owner.toPath(), StandardCharsets.UTF_8).trim().equals(who(auth));
    }

    private String who(Authentication auth) {
        Jwt jwt = ((JwtAuthenticationToken) auth).getToken();
        for (String claim : new String[] {"preferred_username", "email"}) {
            if (jwt.getClaimAsString(claim) != null) return jwt.getClaimAsString(claim);
        }
        return jwt.getSubject();
    }
}
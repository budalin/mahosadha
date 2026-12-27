package dev.mahosadha.identity;

import java.io.Serializable;

public record LocalPrincipal(String sub, String email, String name) implements Serializable {
}

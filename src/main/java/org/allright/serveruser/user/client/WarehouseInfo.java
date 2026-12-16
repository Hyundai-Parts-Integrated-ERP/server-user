package org.allright.serveruser.user.client;

public record WarehouseInfo(
        String code,
        String name,
        String type,
        boolean active
) {
    public boolean isBranch() {
        return "BRANCH".equals(type);
    }
}

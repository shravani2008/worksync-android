package com.example.worksync.data.model;

public enum QRSessionAction {
    ENTRY,
    EXIT;

    public static QRSessionAction fromString(String actionStr) {
        if (actionStr == null) return ENTRY;
        try {
            return QRSessionAction.valueOf(actionStr.toUpperCase().trim());
        } catch (IllegalArgumentException e) {
            return ENTRY;
        }
    }
}

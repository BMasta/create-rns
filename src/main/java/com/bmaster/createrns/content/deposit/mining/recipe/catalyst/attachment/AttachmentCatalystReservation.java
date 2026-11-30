package com.bmaster.createrns.content.deposit.mining.recipe.catalyst.attachment;

import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.Catalyst;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystReservation;

import java.util.Collection;

public class AttachmentCatalystReservation extends CatalystReservation {
    public static final AttachmentCatalystReservation INSTANCE = new AttachmentCatalystReservation();

    @Override
    public AttachmentCatalystReservation copy() {
        return INSTANCE;
    }

    @Override
    public boolean consume(Collection<Catalyst> catalysts) {
        return true;
    }


    private AttachmentCatalystReservation() {
    }
}

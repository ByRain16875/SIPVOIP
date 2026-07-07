package org.pc.viewmodel;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.ObservableList;
import org.pc.contact.Contact;
import org.pc.group.GroupService;

public class GroupViewModel {
    private GroupService groupService;
    private ObservableList<Contact> selectableContacts;
    private ObservableList<Contact> selectedContacts;
    private StringProperty groupName;
    private BooleanProperty creating;
}

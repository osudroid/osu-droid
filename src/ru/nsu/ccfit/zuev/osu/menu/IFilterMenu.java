package ru.nsu.ccfit.zuev.osu.menu;

import android.content.Context;

import com.reco1l.verktex.ui.Scene;

public interface IFilterMenu {

    String getFilter();

    SongMenu.SortOrder getOrder();

    boolean isFavoritesOnly();

    String getFavoriteFolder();

    void loadConfig(Context context);

    Scene getScene();

    void hideMenu();

    void showMenu(SongMenu parent);
}

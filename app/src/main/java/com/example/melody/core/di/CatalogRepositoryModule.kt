package com.example.melody.core.di

import com.example.melody.data.repository.catalog.CatalogRepository
import com.example.melody.data.repository.catalog.SupabaseCatalogRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class CatalogRepositoryModule {
    @Binds
    @Singleton
    abstract fun bindCatalogRepository(repository: SupabaseCatalogRepository): CatalogRepository
}

package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.UzbekistanRegions

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegionDistrictSelector(
    selectedRegion: String,
    selectedDistrict: String,
    onRegionDistrictChanged: (region: String, district: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showRegionSheet by remember { mutableStateOf(false) }
    var showDistrictSheet by remember { mutableStateOf(false) }

    val availableDistricts = remember(selectedRegion) {
        UzbekistanRegions.districtsFor(selectedRegion)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Viloyat va tuman *",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )

        // Quick selection chips for Fergana & Tashkent
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(UzbekistanRegions.quickRegions) { quickRegion ->
                val isSelected = selectedRegion == quickRegion
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        val defaultDist = if (quickRegion == UzbekistanRegions.FERGANA_REGION) {
                            UzbekistanRegions.QUVA_DISTRICT
                        } else {
                            UzbekistanRegions.districtsFor(quickRegion).firstOrNull().orEmpty()
                        }
                        onRegionDistrictChanged(quickRegion, defaultDist)
                    },
                    label = { Text(quickRegion) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    )
                )
            }
        }

        // Step 1: Region Dropdown Card
        OutlinedCard(
            onClick = { showRegionSheet = true },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("select_region_button")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Map,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "1-qadam: Viloyat / Hudud",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = selectedRegion.ifBlank { "Viloyatni tanlang" },
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(Icons.Filled.ArrowDropDown, contentDescription = "Viloyat tanlash")
            }
        }

        // Step 2: District / City Dropdown Card
        OutlinedCard(
            onClick = {
                if (availableDistricts.isEmpty()) showRegionSheet = true
                else showDistrictSheet = true
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("select_district_button")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.LocationCity,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "2-qadam: Tuman / Shahar",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = selectedDistrict.ifBlank { "Tuman yoki shaharni tanlang" },
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(Icons.Filled.ArrowDropDown, contentDescription = "Tuman tanlash")
            }
        }
    }

    if (showRegionSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var search by remember { mutableStateOf("") }
        val filtered = remember(search) {
            val q = search.trim().lowercase()
            if (q.isEmpty()) UzbekistanRegions.allRegions
            else UzbekistanRegions.allRegions.filter { it.name.lowercase().contains(q) }
        }
        ModalBottomSheet(
            onDismissRequest = { showRegionSheet = false },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Hududni tanlang", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Viloyat qidirish…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (search.isNotEmpty()) {
                            IconButton(onClick = { search = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Tozalash")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp)
                ) {
                    items(filtered) { region ->
                        val picked = region.name == selectedRegion
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val firstDist = if (region.name == UzbekistanRegions.FERGANA_REGION) {
                                        UzbekistanRegions.QUVA_DISTRICT
                                    } else {
                                        region.districts.firstOrNull().orEmpty()
                                    }
                                    onRegionDistrictChanged(region.name, firstDist)
                                    showRegionSheet = false
                                    showDistrictSheet = true
                                }
                                .padding(vertical = 14.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = region.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (picked) FontWeight.Bold else FontWeight.Normal,
                                color = if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            if (picked) {
                                Icon(
                                    Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }

    if (showDistrictSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var search by remember { mutableStateOf("") }
        val filtered = remember(availableDistricts, search) {
            val q = search.trim().lowercase()
            if (q.isEmpty()) availableDistricts
            else availableDistricts.filter { it.lowercase().contains(q) }
        }
        ModalBottomSheet(
            onDismissRequest = { showDistrictSheet = false },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "$selectedRegion — tuman/shahar",
                    style = MaterialTheme.typography.titleLarge
                )
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Tuman yoki shahar qidirish…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (search.isNotEmpty()) {
                            IconButton(onClick = { search = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Tozalash")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp)
                ) {
                    items(filtered) { district ->
                        val picked = district == selectedDistrict
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onRegionDistrictChanged(selectedRegion, district)
                                    showDistrictSheet = false
                                }
                                .padding(vertical = 14.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = district,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (picked) FontWeight.Bold else FontWeight.Normal,
                                color = if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            if (picked) {
                                Icon(
                                    Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}
